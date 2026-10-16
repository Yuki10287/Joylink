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
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/admin/orders/{orderId}/shipment-notice")
public class ShipmentNoticeController {
    private final ShipmentNoticeService notices;

    @GetMapping
    @Operation(summary = "管理员查看发货通知及最新邮件结果")
    public ApiResponse<ShipmentNoticeView> get(@PathVariable long orderId, HttpServletRequest request) {
        return ApiResponse.ok(notices.get(orderId), RequestIdFilter.requestId(request));
    }

    @GetMapping("/attempts")
    @Operation(summary = "管理员分页查看发送请求历史")
    public ApiResponse<PageResult<MailAttemptView>> list(@PathVariable long orderId,
            @Valid @ModelAttribute MailAttemptQuery query, HttpServletRequest request) {
        return ApiResponse.ok(notices.listAttempts(orderId, query), RequestIdFilter.requestId(request));
    }

    @PostMapping("/attempts/{attemptId}/verification")
    @Operation(summary = "管理员查询或核实原邮件请求", description = "已有平台标识时查询；未取得标识时使用原标识和内容核实，不新建发送请求。")
    public ApiResponse<MailAttemptView> verify(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable long orderId, @PathVariable long attemptId, HttpServletRequest request) {
        return ApiResponse.ok(notices.verify(principal.getAccountId(), orderId, attemptId),
                RequestIdFilter.requestId(request));
    }

    @PostMapping("/attempts/{attemptId}/retry")
    @Operation(summary = "管理员重试明确失败或取消的邮件", description = "携带所针对的失败请求编号；重复该操作返回第一次创建的后续请求。")
    public ApiResponse<MailAttemptView> retry(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable long orderId, @PathVariable long attemptId, HttpServletRequest request) {
        return ApiResponse.ok(notices.retry(principal.getAccountId(), orderId, attemptId),
                RequestIdFilter.requestId(request));
    }
}
