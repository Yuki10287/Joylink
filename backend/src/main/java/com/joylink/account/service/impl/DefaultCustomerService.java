package com.joylink.account.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.joylink.account.AccountRole;
import com.joylink.account.dto.AccountProfile;
import com.joylink.account.dto.CustomerQuery;
import com.joylink.account.dto.UpdateProfileRequest;
import com.joylink.account.entity.Account;
import com.joylink.account.mapper.AccountMapper;
import com.joylink.account.service.AccountService;
import com.joylink.account.service.CustomerService;
import com.joylink.shared.audit.GameVisitQuery;
import com.joylink.shared.audit.GameVisitView;
import com.joylink.shared.audit.OperationLogEntry;
import com.joylink.shared.audit.OperationLogService;
import com.joylink.shared.audit.enums.*;
import com.joylink.shared.error.BusinessException;
import com.joylink.shared.error.ErrorCode;
import com.joylink.shared.web.response.PageResult;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class DefaultCustomerService implements CustomerService {
    private final AccountMapper accounts;
    private final AccountService sessions;
    private final OperationLogService logs;

    @Override
    @Transactional(readOnly = true)
    public PageResult<AccountProfile> list(CustomerQuery query) {
        var keyword = query.getKeyword() == null ? "" : query.getKeyword().trim();
        // 搜索中的通配符按字面量处理，邮箱或用户名中的下划线不会匹配其他字符。
        var literal = keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        var filter = Wrappers.<Account>lambdaQuery()
                .select(Account::getId, Account::getUsername, Account::getNickname, Account::getEmail,
                        Account::getRole, Account::getCreatedAt)
                .eq(Account::getRole, AccountRole.CUSTOMER)
                .and(StringUtils.hasText(keyword), q -> {
                    q.like(Account::getNickname, literal).or().like(Account::getEmail, literal);
                    // 用户名列只允许 ASCII；中文搜索不能传入该列的 LIKE，避免字符集转换失败。
                    if (keyword.chars().allMatch(c -> c < 128)) q.or().like(Account::getUsername, literal);
                })
                .orderByDesc(Account::getId);
        return PageResult.from(accounts.selectPage(new Page<>(query.getPage(), query.getPageSize()), filter),
                AccountProfile::from);
    }

    @Override
    @Transactional(readOnly = true)
    public AccountProfile get(long customerId) {
        return AccountProfile.from(requireCustomer(customerId, false));
    }

    @Override
    @Transactional
    public AccountProfile update(long adminId, long authVersion, long customerId, UpdateProfileRequest input) {
        sessions.checkSessionForOperation(adminId, authVersion);
        var customer = requireCustomer(customerId, true);
        var detail = JsonNodeFactory.instance.objectNode();
        var fields = detail.putArray("fields");
        if (!Objects.equals(customer.getNickname(), input.getNickname())) fields.add("nickname");
        if (!Objects.equals(customer.getEmail(), input.getEmail())) fields.add("email");
        if (fields.isEmpty()) return AccountProfile.from(customer);
        accounts.update(Wrappers.<Account>lambdaUpdate().eq(Account::getId, customerId)
                .set(Account::getNickname, input.getNickname()).set(Account::getEmail, input.getEmail()));
        customer.setNickname(input.getNickname());
        customer.setEmail(input.getEmail());
        // 只记录修改了哪些字段，不在通用操作日志复制顾客的完整个人资料。
        logs.append(new OperationLogEntry(ActorKind.ADMIN, adminId, OperationSource.REQUEST,
                OperationAction.CUSTOMER_PROFILE_UPDATED, EntityType.ACCOUNT, customerId,
                OperationResult.SUCCESS, detail, LocalDateTime.now()));
        return AccountProfile.from(customer);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<GameVisitView> visits(long customerId, GameVisitQuery query) {
        requireCustomer(customerId, false);
        return logs.listGameVisits(customerId, query);
    }

    private Account requireCustomer(long id, boolean lock) {
        var filter = Wrappers.<Account>lambdaQuery()
                .eq(Account::getId, id).eq(Account::getRole, AccountRole.CUSTOMER);
        if (lock) filter.last("FOR UPDATE");
        var customer = accounts.selectOne(filter);
        if (customer == null) throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
        return customer;
    }
}
