package com.joylink.notification.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.joylink.notification.MailApiClient;
import com.joylink.notification.dto.MailAttemptQuery;
import com.joylink.notification.dto.MailAttemptView;
import com.joylink.notification.dto.ShipmentNoticeView;
import com.joylink.notification.entity.MailAttempt;
import com.joylink.notification.entity.ShipmentNotice;
import com.joylink.notification.enums.MailAttemptState;
import com.joylink.notification.mapper.MailAttemptMapper;
import com.joylink.notification.mapper.ShipmentNoticeMapper;
import com.joylink.notification.service.ShipmentNoticeService;
import com.joylink.shared.audit.OperationLogEntry;
import com.joylink.shared.audit.OperationLogService;
import com.joylink.shared.audit.enums.ActorKind;
import com.joylink.shared.audit.enums.EntityType;
import com.joylink.shared.audit.enums.OperationAction;
import com.joylink.shared.audit.enums.OperationResult;
import com.joylink.shared.audit.enums.OperationSource;
import com.joylink.shared.error.BusinessException;
import com.joylink.shared.error.ErrorCode;
import com.joylink.shared.web.response.PageResult;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@RequiredArgsConstructor
@Transactional(propagation = Propagation.NEVER)
public class DefaultShipmentNoticeService implements ShipmentNoticeService {
    private final ShipmentNoticeMapper notices;
    private final MailAttemptMapper attempts;
    private final MailApiClient client;
    private final OperationLogService logs;
    private final PlatformTransactionManager transactionManager;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public long register(long orderId, String email, String tracking, LocalDateTime shippedAt) {
        var notice = new ShipmentNotice();
        notice.setOrderId(orderId);
        notice.setRecipientEmail(email);
        notice.setSubject("JoyLink 订单 " + orderId + " 已发货");
        notice.setBody("您的 JoyLink 订单 " + orderId + " 已发货。\n发货单号：" + tracking
                + "\n请在收到卡带后确认收货；发货满 72 小时系统将自动确认收货。");
        notice.setCreatedAt(shippedAt);
        notices.insert(notice);
        return newAttempt(orderId, shippedAt).getId();
    }

    @Override
    public synchronized void submitInitial(long attemptId) {
        var attempt = transaction().execute(status -> requireAttempt(attemptId));
        if (attempt.getState() == MailAttemptState.PENDING) call(attempt, null, false);
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ShipmentNoticeView get(long orderId) {
        var notice = requireNotice(orderId);
        var latest = attempts.selectOne(Wrappers.<MailAttempt>lambdaQuery()
                .eq(MailAttempt::getNoticeOrderId, orderId).orderByDesc(MailAttempt::getId).last("LIMIT 1"));
        return new ShipmentNoticeView(orderId, notice.getRecipientEmail(), notice.getCreatedAt(),
                MailAttemptView.from(latest));
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<MailAttemptView> listAttempts(long orderId, MailAttemptQuery query) {
        requireNotice(orderId);
        return PageResult.from(attempts.selectPage(new Page<>(query.getPage(), query.getPageSize()),
                Wrappers.<MailAttempt>lambdaQuery().eq(MailAttempt::getNoticeOrderId, orderId)
                        .orderByDesc(MailAttempt::getId)), MailAttemptView::from);
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public synchronized MailAttemptView verify(long adminId, long orderId, long attemptId) {
        var attempt = transaction().execute(status -> requireOwnedAttempt(orderId, attemptId));
        if (isFinished(attempt.getState())) return MailAttemptView.from(attempt);
        return call(attempt, adminId, true);
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public synchronized MailAttemptView retry(long adminId, long orderId, long failedAttemptId) {
        var retry = transaction().execute(status -> {
            var failed = requireOwnedAttempt(orderId, failedAttemptId);
            if (failed.getState() != MailAttemptState.FAILED && failed.getState() != MailAttemptState.CANCELLED) {
                throw new BusinessException(ErrorCode.MAIL_STATE_CONFLICT);
            }
            var next = attempts.selectOne(Wrappers.<MailAttempt>lambdaQuery()
                    .eq(MailAttempt::getNoticeOrderId, orderId).gt(MailAttempt::getId, failedAttemptId)
                    .orderByAsc(MailAttempt::getId).last("LIMIT 1"));
            if (next != null) return new Retry(next, false);
            var now = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
            next = newAttempt(orderId, now);
            var detail = JsonNodeFactory.instance.objectNode().put("failed_attempt_id", Long.toString(failedAttemptId))
                    .put("attempt_id", next.getId().toString());
            logs.append(new OperationLogEntry(ActorKind.ADMIN, adminId, OperationSource.REQUEST,
                    OperationAction.SHIPMENT_MAIL_RETRY, EntityType.SHIPMENT_NOTICE, orderId,
                    OperationResult.SUCCESS, detail, now));
            return new Retry(next, true);
        });
        return retry.created() ? call(retry.attempt(), adminId, false) : MailAttemptView.from(retry.attempt());
    }

    private MailAttemptView call(MailAttempt attempt, Long adminId, boolean verification) {
        var notice = transaction().execute(status -> requireNotice(attempt.getNoticeOrderId()));
        boolean query = verification && attempt.getPlatformMessageId() != null;
        var startedAt = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
        var result = query ? client.query(attempt.getPlatformMessageId())
                : client.submit(attempt.getRequestKey(), notice.getRecipientEmail(), notice.getSubject(), notice.getBody());
        var endedAt = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
        var saved = transaction().execute(status -> {
            var current = requireOwnedAttempt(notice.getOrderId(), attempt.getId());
            if (!isFinished(current.getState()) && (result.hasMailState() || !verification)) {
                var newState = result.hasMailState() ? result.state()
                        : result.rejected() ? MailAttemptState.FAILED : MailAttemptState.UNKNOWN;
                if (attempts.update(null, Wrappers.<MailAttempt>lambdaUpdate()
                        .eq(MailAttempt::getId, current.getId()).eq(MailAttempt::getState, current.getState())
                        .set(MailAttempt::getState, newState).set(MailAttempt::getUpdatedAt, endedAt)
                        .set(MailAttempt::getPlatformMessageId, result.messageId())
                        .set(MailAttempt::getFailureReason, result.failureReason())) != 1) {
                    throw new IllegalStateException("Mail result update did not affect its request");
                }
            }
            var outcome = result.hasMailState() ? OperationResult.SUCCESS
                    : !verification && result.rejected() ? OperationResult.REJECTED : OperationResult.FAILED;
            var detail = JsonNodeFactory.instance.objectNode().put("attempt_id", attempt.getId().toString())
                    .put("started_at", startedAt.toInstant(ZoneOffset.UTC).toString())
                    .put("ended_at", endedAt.toInstant(ZoneOffset.UTC).toString())
                    .put("verification", verification);
            if (result.state() != null) detail.put("mail_state", result.state().name());
            if (result.httpStatus() != null) detail.put("http_status", result.httpStatus());
            if (result.failureReason() != null) detail.put("reason", result.failureReason());
            logs.append(new OperationLogEntry(adminId == null ? ActorKind.SYSTEM : ActorKind.ADMIN,
                    adminId, OperationSource.REQUEST,
                    query ? OperationAction.SHIPMENT_MAIL_QUERY : OperationAction.SHIPMENT_MAIL_ATTEMPT,
                    EntityType.SHIPMENT_NOTICE, notice.getOrderId(), outcome, detail, endedAt));
            return MailAttemptView.from(requireAttempt(attempt.getId()));
        });
        if (verification && !result.hasMailState()) {
            throw new BusinessException(ErrorCode.MAIL_VERIFICATION_FAILED, result.failureReason());
        }
        return saved;
    }

    private MailAttempt newAttempt(long orderId, LocalDateTime createdAt) {
        var attempt = new MailAttempt();
        attempt.setNoticeOrderId(orderId);
        attempt.setRequestKey(UUID.randomUUID().toString());
        attempt.setState(MailAttemptState.PENDING);
        attempt.setCreatedAt(createdAt);
        attempt.setUpdatedAt(createdAt);
        attempts.insert(attempt);
        return attempt;
    }

    private ShipmentNotice requireNotice(long orderId) {
        var notice = notices.selectById(orderId);
        if (notice == null) throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
        return notice;
    }

    private MailAttempt requireAttempt(long attemptId) {
        var attempt = attempts.selectById(attemptId);
        if (attempt == null) throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
        return attempt;
    }

    private MailAttempt requireOwnedAttempt(long orderId, long attemptId) {
        var attempt = requireAttempt(attemptId);
        if (attempt.getNoticeOrderId() != orderId) throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
        return attempt;
    }

    private boolean isFinished(MailAttemptState state) {
        return state == MailAttemptState.SUBMITTED || state == MailAttemptState.FAILED || state == MailAttemptState.CANCELLED;
    }

    private TransactionTemplate transaction() {
        return new TransactionTemplate(transactionManager);
    }

    private record Retry(MailAttempt attempt, boolean created) {}
}
