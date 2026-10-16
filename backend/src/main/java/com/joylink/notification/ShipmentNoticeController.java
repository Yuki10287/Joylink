package com.joylink.notification;

import com.joylink.account.security.AccountPrincipal;
import com.joylink.notification.dto.MailAttemptQuery;
import com.joylink.notification.dto.MailAttemptView;
import com.joylink.notification.dto.ShipmentNoticeView;
import com.joylink.notification.service.ShipmentNoticeService;
import com.joylink.shared.web.RequestIdFilter;
import com.joylink.shared.web.response.ApiResponse;
import com.joylink.shared.web.response.PageResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "发货通知", description = "仅管理员（ADMIN）可访问；具体操作范围见接口说明。")
@SecurityRequirement(name = "sessionCookie")
@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", ref = "#/components/responses/Error403")
@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/api/admin/orders/{orderId}/shipment-notice", produces = MediaType.APPLICATION_JSON_VALUE)
public class ShipmentNoticeController {
    private final ShipmentNoticeService notices;

    @Operation(operationId = "getShipmentNotice", summary = "查看发货通知及最新邮件结果", description = "仅管理员。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @GetMapping
    public ApiResponse<ShipmentNoticeView> get(@Parameter(schema = @Schema(implementation = String.class, pattern = "^[0-9]+$")) @PathVariable long orderId, HttpServletRequest request) {
        return ApiResponse.ok(notices.get(orderId), RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "listShipmentMailAttempts", summary = "分页查看发送请求历史", description = "仅管理员。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @GetMapping("/attempts")
    public ApiResponse<PageResult<MailAttemptView>> list(@Parameter(schema = @Schema(implementation = String.class, pattern = "^[0-9]+$")) @PathVariable long orderId,
            @ParameterObject @Valid @ModelAttribute MailAttemptQuery query, HttpServletRequest request) {
        return ApiResponse.ok(notices.listAttempts(orderId, query), RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "verifyShipmentMailAttempt", summary = "查询或核实原邮件请求", description = "仅管理员；已有平台标识时查询，否则使用原标识和内容核实，不新建发送请求。核实失败返回 MAIL_VERIFICATION_FAILED。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", ref = "#/components/responses/Error503")
    @PostMapping("/attempts/{attemptId}/verification")
    public ApiResponse<MailAttemptView> verify(@AuthenticationPrincipal AccountPrincipal principal,
            @Parameter(schema = @Schema(implementation = String.class, pattern = "^[0-9]+$")) @PathVariable long orderId, @Parameter(schema = @Schema(implementation = String.class, pattern = "^[0-9]+$")) @PathVariable long attemptId, HttpServletRequest request) {
        return ApiResponse.ok(notices.verify(principal.getAccountId(), orderId, attemptId),
                RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "retryShipmentMailAttempt", summary = "重试明确失败或取消的邮件", description = "仅管理员；携带所针对的失败请求编号，重复操作返回首次创建的后续请求。状态不允许时返回 MAIL_STATE_CONFLICT。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", ref = "#/components/responses/Error409")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", ref = "#/components/responses/Error503")
    @PostMapping("/attempts/{attemptId}/retry")
    public ApiResponse<MailAttemptView> retry(@AuthenticationPrincipal AccountPrincipal principal,
            @Parameter(schema = @Schema(implementation = String.class, pattern = "^[0-9]+$")) @PathVariable long orderId, @Parameter(schema = @Schema(implementation = String.class, pattern = "^[0-9]+$")) @PathVariable long attemptId, HttpServletRequest request) {
        return ApiResponse.ok(notices.retry(principal.getAccountId(), orderId, attemptId),
                RequestIdFilter.requestId(request));
    }
}
