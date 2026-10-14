package com.joylink.account.address.controller;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.joylink.account.address.dto.AddressRequest;
import com.joylink.account.address.dto.AddressResponse;
import com.joylink.account.address.service.UserAddressService;
import com.joylink.account.auth.service.CurrentUser;

/** 当前登录顾客的收货地址接口。 */
@RestController
@RequestMapping("/api/addresses")
public class UserAddressController {

    private final UserAddressService service;
    private final CurrentUser currentUser;

    public UserAddressController(UserAddressService service, CurrentUser currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @GetMapping
    public List<AddressResponse> list(HttpServletRequest request) {
        return service.list(currentUser.requireId(request));
    }

    @PostMapping
    public ResponseEntity<AddressResponse> create(@Valid @RequestBody AddressRequest body,
            HttpServletRequest request) {
        AddressResponse response = service.create(currentUser.requireId(request), body);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PutMapping("/{addressId}")
    public AddressResponse update(@PathVariable long addressId,
            @Valid @RequestBody AddressRequest body, HttpServletRequest request) {
        return service.update(currentUser.requireId(request), addressId, body);
    }

    @DeleteMapping("/{addressId}")
    public ResponseEntity<Void> delete(@PathVariable long addressId, HttpServletRequest request) {
        service.delete(currentUser.requireId(request), addressId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{addressId}/default")
    public AddressResponse setDefault(@PathVariable long addressId,
            HttpServletRequest request) {
        return service.setDefault(currentUser.requireId(request), addressId);
    }

}
