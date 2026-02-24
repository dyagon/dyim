package com.dyim.shared;

/**
 * 全局错误码，与 Packet 中的 code 字段对应。
 */
public final class ErrorCode {

    private ErrorCode() {}

    /** 成功 */
    public static final int OK = 0;

    /** 无效或过期 token */
    public static final int INVALID_TOKEN = 1001;

    /** 未登录或未通过 LoginHandler */
    public static final int NOT_LOGGED_IN = 1002;

    /** 参数错误 */
    public static final int BAD_REQUEST = 1003;

    /** 内部错误 */
    public static final int INTERNAL_ERROR = 5000;
}
