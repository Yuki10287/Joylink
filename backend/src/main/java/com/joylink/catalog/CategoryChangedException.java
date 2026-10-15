package com.joylink.catalog;

import org.springframework.dao.TransientDataAccessException;

/** 锁定分类后发现游戏已迁移；调用方必须回滚并重新执行整个业务事务。 */
public class CategoryChangedException extends TransientDataAccessException {
    public CategoryChangedException() {
        super("Game category changed; retry the complete transaction");
    }
}
