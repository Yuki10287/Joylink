package com.joylink.operations;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.joylink.account.service.AccountService;
import com.joylink.account.service.CustomerService;
import com.joylink.catalog.service.CatalogService;
import com.joylink.shared.audit.*;
import com.joylink.shared.audit.enums.*;
import com.joylink.shared.web.response.PageResult;
import java.time.LocalDateTime;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@RequiredArgsConstructor
public class DefaultCustomerVisitService implements CustomerVisitService {
    private final AccountService accounts;
    private final CustomerService customers;
    private final CatalogService catalog;
    private final OperationLogService logs;
    private final ObjectMapper json;

    @Override
    @PreAuthorize("hasRole('CUSTOMER')")
    @Transactional
    public void record(long customerId, long authVersion, long gameId) {
        accounts.checkSessionForOperation(customerId, authVersion);
        var game = catalog.getGame(gameId, true);
        var detail = new GameVisitDetail(game.name(), game.coverUrl());
        logs.append(new OperationLogEntry(ActorKind.CUSTOMER, customerId, OperationSource.REQUEST,
                OperationAction.GAME_VIEWED, EntityType.GAME, gameId, OperationResult.SUCCESS,
                json.valueToTree(detail), LocalDateTime.now()));
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public PageResult<GameVisitView> list(long customerId, GameVisitQuery query) {
        customers.get(customerId);
        var filter = new OperationLogQuery();
        filter.setAction(OperationAction.GAME_VIEWED);
        filter.setEntityType(EntityType.GAME);
        filter.setResult(OperationResult.SUCCESS);
        filter.setPage(query.getPage());
        filter.setPageSize(query.getPageSize());
        var scope = new OperationLogScope(ActorKind.CUSTOMER, customerId,
                query.getStartDate() == null ? null : query.getStartDate().atStartOfDay(),
                query.getEndDate() == null ? null : query.getEndDate().plusDays(1).atStartOfDay(), Set.of(), true);
        var page = logs.list(filter, scope);
        var visits = page.list().stream().map(log -> {
            var detail = json.convertValue(log.detail(), GameVisitDetail.class);
            return new GameVisitView(log.id(), log.entityId(), detail.gameName(), detail.coverUrl(), log.occurredAt());
        }).toList();
        return new PageResult<>(visits, page.total(), page.page(), page.pageSize());
    }
}
