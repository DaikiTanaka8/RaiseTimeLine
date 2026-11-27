package com.raisetimeline.exception;

import com.raisetimeline.dto.ErrorResponse.FieldErrorItem;
import java.util.ArrayList;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;

/**
 * 重複（409）. 登録済みのメールアドレス・使用済みの handle.
 */
public class ConflictException extends RuntimeException {

  static final String EMAIL_MESSAGE = "このメールアドレスは既に登録されています";
  static final String HANDLE_MESSAGE = "このIDは既に使われています";

  private final String code;
  private final transient List<FieldErrorItem> fieldErrors;

  private ConflictException(String code, String message, List<FieldErrorItem> fieldErrors) {
    super(message);
    this.code = code;
    this.fieldErrors = List.copyOf(fieldErrors);
  }

  /**
   * 事前チェックの結果から作る.
   *
   * @return 重複がなければ null
   */
  public static ConflictException ofDuplicates(boolean emailTaken, boolean handleTaken) {
    List<FieldErrorItem> errors = new ArrayList<>();
    if (emailTaken) {
      errors.add(new FieldErrorItem("email", EMAIL_MESSAGE));
    }
    if (handleTaken) {
      errors.add(new FieldErrorItem("handle", HANDLE_MESSAGE));
    }
    if (errors.isEmpty()) {
      return null;
    }
    if (errors.size() == 2) {
      return new ConflictException("DUPLICATE", "メールアドレスとIDは既に使われています", errors);
    }
    return emailTaken
        ? new ConflictException("EMAIL_TAKEN", EMAIL_MESSAGE, errors)
        : new ConflictException("HANDLE_TAKEN", HANDLE_MESSAGE, errors);
  }

  /**
   * 同時登録などで INSERT 時に UNIQUE 制約違反になったとき、制約名から作る.
   *
   * @return users の UNIQUE 制約でなければ null
   */
  public static ConflictException fromDuplicateKey(DuplicateKeyException e) {
    String detail = String.valueOf(e.getMostSpecificCause().getMessage());
    if (detail.contains("uq_users_email")) {
      return ofDuplicates(true, false);
    }
    if (detail.contains("uq_users_handle_lower")) {
      return ofDuplicates(false, true);
    }
    return null;
  }

  public String getCode() {
    return code;
  }

  public List<FieldErrorItem> getFieldErrors() {
    return fieldErrors;
  }
}
