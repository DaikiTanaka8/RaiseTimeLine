package com.raisetimeline.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.raisetimeline.IntegrationTestBase;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** F12 画像アップロードの受け入れ条件. */
class ImageControllerTest extends IntegrationTestBase {

  private static final int MB = 1024 * 1024;

  @Autowired
  private MockMvc mockMvc;

  private long alice;

  @BeforeEach
  void createUsers() {
    alice = insertUser("alice", "アリス");
  }

  @Test
  void 投稿用の4MBのpngはUUIDのキーで保存され署名付きURLで取得できる() throws Exception {
    byte[] png = pngBytes(4 * MB);
    String json = upload(alice, file("photo.png", png), "post")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.imageKey",
            matchesPattern("posts/\\d{4}/\\d{2}/[0-9a-f-]{36}\\.png")))
        .andExpect(jsonPath("$.url", startsWith("http")))
        .andReturn().getResponse().getContentAsString();
    String key = JsonPath.read(json, "$.imageKey");
    String url = JsonPath.read(json, "$.url");

    assertThat(existsInS3(key)).isTrue();
    assertThat(jdbcTemplate.queryForMap("SELECT user_id, purpose FROM uploads WHERE image_key = ?",
        key)).containsEntry("user_id", alice).containsEntry("purpose", "post");

    HttpResponse<byte[]> response = HttpClient.newHttpClient().send(
        HttpRequest.newBuilder(URI.create(url)).build(), HttpResponse.BodyHandlers.ofByteArray());
    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body()).isEqualTo(png);
    assertThat(response.headers().firstValue("Content-Type")).contains("image/png");
  }

  @Test
  void アイコン用はユーザーごとのキーになり元のファイル名と拡張子は使わない() throws Exception {
    byte[] jpeg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3};
    upload(alice, file("../../evil.gif", jpeg), "avatar")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.imageKey",
            matchesPattern("avatars/" + alice + "/[0-9a-f-]{36}\\.jpg")));
  }

  @Test
  void 拡張子だけjpgにしたpdfは415で保存されない() throws Exception {
    byte[] pdf = "%PDF-1.7\n...".getBytes(StandardCharsets.US_ASCII);
    upload(alice, file("doc.jpg", pdf), "post")
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(jsonPath("$.code").value("UNSUPPORTED_IMAGE_TYPE"))
        .andExpect(jsonPath("$.message").value("jpeg・png・gif・webp のみ使えます"));
    assertThat(countUploads()).isZero();
  }

  @Test
  void サイズは5MBちょうどまで保存でき超えると413() throws Exception {
    upload(alice, file("ok.png", pngBytes(5 * MB)), "post").andExpect(status().isOk());

    upload(alice, file("big.png", pngBytes(5 * MB + 1)), "post")
        .andExpect(status().isPayloadTooLarge())
        .andExpect(jsonPath("$.code").value("IMAGE_TOO_LARGE"))
        .andExpect(jsonPath("$.message").value("画像は5MB以下にしてください"));
    assertThat(countUploads()).isEqualTo(1);
  }

  @Test
  void ファイルがないか空なら400で用途が不正でも400() throws Exception {
    mockMvc.perform(multipart("/api/images").param("purpose", "post")
            .cookie(accessCookie(alice)).header("X-Requested-With", "XMLHttpRequest"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("IMAGE_REQUIRED"))
        .andExpect(jsonPath("$.message").value("画像を選択してください"));
    upload(alice, file("empty.png", new byte[0]), "post")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("IMAGE_REQUIRED"));

    for (String purpose : new String[] {"banner", ""}) {
      upload(alice, file("a.png", pngBytes(100)), purpose)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("INVALID_IMAGE_PURPOSE"))
          .andExpect(jsonPath("$.message").value("画像の用途が不正です"));
    }
    assertThat(countUploads()).isZero();
  }

  @Test
  void XRequestedWithヘッダーがなければ403() throws Exception {
    mockMvc.perform(multipart("/api/images").file(file("a.png", pngBytes(100)))
            .param("purpose", "post").cookie(accessCookie(alice)))
        .andExpect(status().isForbidden());
    assertThat(countUploads()).isZero();
  }

  @Test
  void 未ログインは401でmultipart以外は415() throws Exception {
    mockMvc.perform(multipart("/api/images").file(file("a.png", pngBytes(100)))
            .param("purpose", "post").header("X-Requested-With", "XMLHttpRequest"))
        .andExpect(status().isUnauthorized());

    mockMvc.perform(post("/api/images").cookie(accessCookie(alice))
            .header("X-Requested-With", "XMLHttpRequest")
            .contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(jsonPath("$.message").value("multipart/form-data で送信してください"));
    assertThat(countUploads()).isZero();
  }

  private ResultActions upload(long userId, MockMultipartFile file, String purpose)
      throws Exception {
    return mockMvc.perform(multipart("/api/images").file(file).param("purpose", purpose)
        .cookie(accessCookie(userId)).header("X-Requested-With", "XMLHttpRequest"));
  }

  private static MockMultipartFile file(String name, byte[] data) {
    return new MockMultipartFile("file", name, "image/png", data);
  }

  private int countUploads() {
    return jdbcTemplate.queryForObject("SELECT count(*) FROM uploads", Integer.class);
  }
}
