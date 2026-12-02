package kr.meeor.nickname.api;

public record ApiWriteResult(
        boolean success,
        String errorKey
) {
    public static ApiWriteResult ok() {
        return new ApiWriteResult(true, "");
    }

    public static ApiWriteResult failure(String errorKey) {
        return new ApiWriteResult(false, errorKey == null ? "nickname.unknown_error" : errorKey);
    }
}
