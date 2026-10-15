package com.joylink.order.service.impl;

import com.joylink.account.service.AccountService;
import com.joylink.catalog.service.CatalogService;
import com.joylink.order.dto.CartView;
import com.joylink.order.dto.RentalDaysRequest;
import com.joylink.order.entity.CartItem;
import com.joylink.order.entity.RentalCart;
import com.joylink.order.mapper.CartItemMapper;
import com.joylink.order.mapper.RentalCartMapper;
import com.joylink.order.service.CartService;
import com.joylink.shared.error.BusinessException;
import com.joylink.shared.error.ErrorCode;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@PreAuthorize("hasRole('CUSTOMER')")
@RequiredArgsConstructor
public class DefaultCartService implements CartService {
    private final RentalCartMapper carts;
    private final CartItemMapper items;
    private final CatalogService catalog;
    private final AccountService accounts;

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CartView get(long customerId) {
        return view(customerId);
    }

    @Override
    @Transactional
    public CartView add(long customerId, long authVersion, long gameId) {
        lockCart(customerId, authVersion);
        if (items.selectByKey(customerId, gameId) == null) {
            var games = catalog.getRentalGames(List.of(gameId));
            if (games.isEmpty()) throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
            if (!games.get(0).rentable()) throw new BusinessException(ErrorCode.GAME_NOT_RENTABLE);
            var item = new CartItem();
            item.setCustomerId(customerId);
            item.setGameId(gameId);
            items.insert(item);
        }
        return view(customerId);
    }

    @Override
    @Transactional
    public CartView remove(long customerId, long authVersion, long gameId) {
        lockCart(customerId, authVersion);
        items.deleteByKey(customerId, gameId);
        return view(customerId);
    }

    @Override
    @Transactional
    public CartView changeRentalDays(long customerId, long authVersion, RentalDaysRequest request) {
        lockCart(customerId, authVersion);
        var cart = new RentalCart();
        cart.setCustomerId(customerId);
        cart.setRentalDays(request.rentalDays());
        carts.updateById(cart);
        return view(customerId);
    }

    private void lockCart(long customerId, long authVersion) {
        accounts.checkSessionForOperation(customerId, authVersion);
        carts.createOrLock(customerId);
    }

    private CartView view(long customerId) {
        var cart = carts.selectById(customerId);
        var ids = items.selectByCustomerId(customerId).stream().map(CartItem::getGameId).toList();
        return CartView.from(cart == null ? null : cart.getRentalDays(), catalog.getRentalGames(ids));
    }
}
