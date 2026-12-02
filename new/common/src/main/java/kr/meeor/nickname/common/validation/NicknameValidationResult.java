package kr.meeor.nickname.common.validation;

public record NicknameValidationResult(boolean valid, String errorKey) {
    public static NicknameValidationResult ok() {
        return new NicknameValidationResult(true, "");
    }

    public static NicknameValidationResult error(String errorKey) {
        return new NicknameValidationResult(false, errorKey);
    }
}
