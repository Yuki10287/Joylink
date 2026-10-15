package com.joylink.shared.audit.enums;

/** 仅列入当前设计已确定的编码；其他操作随对应业务用例补充。 */
public enum OperationAction {
    ORDER_STATE_CHANGED,
    ORDER_CREATE,
    ORDER_PAY,
    ORDER_CANCEL,
    SHIPMENT_MAIL_QUERY,
    ADDRESS_CREATED,
    ADDRESS_UPDATED,
    ADDRESS_DELETED,
    CATEGORY_CREATED,
    CATEGORY_UPDATED,
    CATEGORY_DELETED,
    GAME_CREATED,
    GAME_UPDATED,
    GAME_STOCK_CHANGED
}
