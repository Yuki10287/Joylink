package com.joylink.account.service;

import com.joylink.account.dto.AccountProfile;
import com.joylink.account.dto.CustomerQuery;
import com.joylink.account.dto.UpdateProfileRequest;
import com.joylink.shared.audit.GameVisitQuery;
import com.joylink.shared.audit.GameVisitView;
import com.joylink.shared.web.response.PageResult;
import jakarta.validation.Valid;

public interface CustomerService {
    PageResult<AccountProfile> list(@Valid CustomerQuery query);
    AccountProfile get(long customerId);
    AccountProfile update(long adminId, long authVersion, long customerId, @Valid UpdateProfileRequest input);
    PageResult<GameVisitView> visits(long customerId, @Valid GameVisitQuery query);
}
