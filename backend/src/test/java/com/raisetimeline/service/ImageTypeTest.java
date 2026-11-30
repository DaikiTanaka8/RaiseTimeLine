package com.raisetimeline.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** F12: 画像の形式は拡張子ではなく中身（マジックナンバー）で判定する. */
class ImageTypeTest {

  @Test
  void jpegとpngとgifとwebpを中身で判定する() {
    assertThat(ImageType.detect(bytes(0xFF, 0xD8, 0xFF, 0xE0, 0, 0))).contains(ImageType.JPEG);
    assertThat(ImageType.detect(bytes(0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0)))
        .contains(ImageType.PNG);
    assertThat(ImageType.detect(ascii("GIF87a..."))).contains(ImageType.GIF);
    assertThat(ImageType.detect(ascii("GIF89a..."))).contains(ImageType.GIF);
    assertThat(ImageType.detect(ascii("RIFF\0\0\0\0WEBPVP8 "))).contains(ImageType.WEBP);
  }

  @Test
  void pdfやsvgやwebp以外のRIFFや短すぎるデータは対応外() {
    assertThat(ImageType.detect(ascii("%PDF-1.7\n"))).isEmpty();
    assertThat(ImageType.detect(ascii("<svg xmlns=\"http://www.w3.org/2000/svg\"></svg>"))).isEmpty();
    assertThat(ImageType.detect(ascii("RIFF\0\0\0\0WAVEfmt "))).isEmpty();
    assertThat(ImageType.detect(bytes(0xFF, 0xD8))).isEmpty();
    assertThat(ImageType.detect(new byte[0])).isEmpty();
  }

  @Test
  void 拡張子とContentTypeは判定した形式から決まる() {
    assertThat(ImageType.JPEG.extension()).isEqualTo("jpg");
    assertThat(ImageType.WEBP.contentType()).isEqualTo("image/webp");
  }

  private static byte[] bytes(int... values) {
    byte[] data = new byte[values.length];
    for (int i = 0; i < values.length; i++) {
      data[i] = (byte) values[i];
    }
    return data;
  }

  private static byte[] ascii(String s) {
    return s.getBytes(StandardCharsets.ISO_8859_1);
  }
}
