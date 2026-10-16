package com.joylink.shared.error;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {
    INVALID_REQUEST(400, "请求内容无法识别，请检查后重试"),
    VALIDATION_FAILED(400, "请检查填写内容"),
    AUTHENTICATION_REQUIRED(401, "请登录后再操作"),
    INVALID_CREDENTIALS(401, "用户名或密码错误"),
    ACCESS_DENIED(403, "无权执行此操作"),
    CSRF_TOKEN_INVALID(403, "页面安全凭据已失效，请刷新后重试"),
    RESOURCE_NOT_FOUND(404, "请求的资源不存在"),
    METHOD_NOT_ALLOWED(405, "该请求方式不受支持"),
    NOT_ACCEPTABLE(406, "不支持所要求的响应格式"),
    REQUEST_TOO_LARGE(413, "请求内容过大"),
    UNSUPPORTED_MEDIA_TYPE(415, "请求内容类型不受支持"),
    INTERNAL_ERROR(500, "系统暂时无法完成请求"),
    SERVICE_UNAVAILABLE(503, "服务暂时不可用，请稍后再试"),
    USERNAME_ALREADY_EXISTS(409, "用户名已被使用，请更换用户名"),
    CURRENT_PASSWORD_INCORRECT(400, "原密码不正确"),
    GAME_NOT_RENTABLE(409, "所选游戏当前不可租"),
    INSUFFICIENT_STOCK(409, "所选游戏可租库存不足"),
    STOCK_BELOW_OCCUPIED(409, "总库存不能低于当前占用量"),
    CATEGORY_NOT_EMPTY(409, "分类中仍有游戏，不能删除"),
    CONFIRMATION_CONTENT_MISMATCH(409, "确认内容已变化，请重新确认"),
    ORDER_STATE_CONFLICT(409, "当前订单状态不允许此操作"),
    PAYMENT_DEADLINE_PASSED(409, "支付期限已过，订单已取消"),
    MAIL_STATE_CONFLICT(409, "当前邮件状态不允许此操作"),
    MAIL_VERIFICATION_FAILED(503, "邮件结果核实失败，请稍后再试");

    private final int httpStatus;
    private final String defaultMessage;

    /** 未登记的状态返回 null，由框架保留原响应。 */
    public static ErrorCode fromHttpStatus(int status) {
        return switch (status) {
            case 400 -> INVALID_REQUEST;
            case 401 -> AUTHENTICATION_REQUIRED;
            case 403 -> ACCESS_DENIED;
            case 404 -> RESOURCE_NOT_FOUND;
            case 405 -> METHOD_NOT_ALLOWED;
            case 406 -> NOT_ACCEPTABLE;
            case 413 -> REQUEST_TOO_LARGE;
            case 415 -> UNSUPPORTED_MEDIA_TYPE;
            case 500 -> INTERNAL_ERROR;
            case 503 -> SERVICE_UNAVAILABLE;
            default -> null;
        };
    }
}
