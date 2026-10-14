package com.joylink.order.cart.service.impl;

import com.joylink.order.cart.dto.CartItemResponse;
import com.joylink.order.cart.dto.CartResponse;
import com.joylink.order.cart.exception.CartItemAlreadyExistsException;
import com.joylink.order.cart.exception.CartItemNotFoundException;
import com.joylink.order.cart.exception.GameNotRentableException;
import com.joylink.order.cart.exception.InvalidRentalDaysException;
import com.joylink.order.cart.mapper.RentalCartMapper;
import com.joylink.order.cart.mapper.model.RentableGameRow;
import com.joylink.order.cart.mapper.model.RentalCartRow;
import com.joylink.order.cart.model.RentalCart;
import com.joylink.order.cart.service.RentalCartService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Set;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 当前用户租赁车服务。
 *
 * AI 辅助：租赁车状态流转和金额汇总经 Codex 协助整理；加入租赁车不扣库存，订单阶段
 * 再处理库存锁定。
 */
@Service
public class RentalCartServiceImpl implements RentalCartService {

    public static final int DEFAULT_RENTAL_DAYS = 3;
    private static final Set<Integer> SUPPORTED_RENTAL_DAYS = Set.of(3, 7, 14);
    private static final BigDecimal ZERO_MONEY = BigDecimal.ZERO.setScale(2);

    private final RentalCartMapper mapper;

    public RentalCartServiceImpl(RentalCartMapper mapper) {
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public CartResponse getCart(long userId) {
        RentalCart cart = mapper.findCartByUserId(userId);
        if (cart == null) {
            return emptyCart();
        }
        return toResponse(cart.getRentalDays(), mapper.findCartItems(userId));
    }

    @Transactional
    public CartResponse updateRentalDays(long userId, Integer rentalDays) {
        validateRentalDays(rentalDays);
        RentalCart cart = getOrCreateCart(userId);
        mapper.updateRentalDays(cart.getId(), userId, rentalDays);
        return getCart(userId);
    }

    @Transactional
    public CartResponse addItem(long userId, long gameId) {
        if (gameId <= 0) {
            throw new GameNotRentableException();
        }
        RentableGameRow game = mapper.findRentableGameById(gameId);
        if (game == null) {
            throw new GameNotRentableException();
        }

        RentalCart cart = getOrCreateCart(userId);
        if (mapper.countCartItem(cart.getId(), gameId) > 0) {
            throw new CartItemAlreadyExistsException();
        }
        try {
            mapper.insertCartItem(cart.getId(), gameId);
        } catch (DuplicateKeyException exception) {
            // 唯一键是并发场景下的最终约束，统一映射为业务冲突。
            throw new CartItemAlreadyExistsException();
        }
        return getCart(userId);
    }

    @Transactional
    public CartResponse removeItem(long userId, long gameId) {
        RentalCart cart = mapper.findCartByUserId(userId);
        if (cart == null || gameId <= 0
                || mapper.deleteCartItem(cart.getId(), gameId) == 0) {
            throw new CartItemNotFoundException();
        }
        return getCart(userId);
    }

    private RentalCart getOrCreateCart(long userId) {
        RentalCart existing = mapper.findCartByUserId(userId);
        if (existing != null) {
            return existing;
        }

        RentalCart created = new RentalCart();
        created.setUserId(userId);
        created.setRentalDays(DEFAULT_RENTAL_DAYS);
        try {
            mapper.insertCart(created);
            return created;
        } catch (DuplicateKeyException exception) {
            // 同一用户并发创建时回读唯一键已保证的那一行。
            RentalCart concurrent = mapper.findCartByUserId(userId);
            if (concurrent != null) {
                return concurrent;
            }
            throw exception;
        }
    }

    private void validateRentalDays(Integer rentalDays) {
        if (rentalDays == null || !SUPPORTED_RENTAL_DAYS.contains(rentalDays)) {
            throw new InvalidRentalDaysException();
        }
    }

    private CartResponse emptyCart() {
        return new CartResponse(DEFAULT_RENTAL_DAYS, List.of(), ZERO_MONEY, ZERO_MONEY, ZERO_MONEY);
    }

    private CartResponse toResponse(Integer rentalDays, List<RentalCartRow> rows) {
        int effectiveDays = SUPPORTED_RENTAL_DAYS.contains(rentalDays)
                ? rentalDays
                : DEFAULT_RENTAL_DAYS;
        List<RentalCartRow> safeRows = rows == null ? List.of() : rows;
        List<CartItemResponse> items = safeRows.stream()
                .filter(row -> row.getItemId() != null && row.getGameId() != null)
                .map(this::toItem)
                .toList();

        BigDecimal rentAmount = items.stream()
                .map(item -> money(item.dailyRent()).multiply(BigDecimal.valueOf(effectiveDays)))
                .reduce(ZERO_MONEY, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal depositAmount = items.stream()
                .map(item -> money(item.deposit()))
                .reduce(ZERO_MONEY, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal payableAmount = rentAmount.add(depositAmount).setScale(2, RoundingMode.HALF_UP);
        return new CartResponse(effectiveDays, items, rentAmount, depositAmount, payableAmount);
    }

    private CartItemResponse toItem(RentalCartRow row) {
        return new CartItemResponse(
                row.getItemId(),
                row.getGameId(),
                row.getGameName(),
                row.getCoverUrl(),
                money(row.getDailyRent()),
                money(row.getDeposit()),
                defaultQuantity(row.getTotalQuantity()),
                defaultQuantity(row.getAvailableQuantity()));
    }

    private Integer defaultQuantity(Integer quantity) {
        return quantity == null ? 0 : quantity;
    }

    private BigDecimal money(BigDecimal value) {
        return value == null ? ZERO_MONEY : value.setScale(2, RoundingMode.HALF_UP);
    }
}
