package com.joylink.catalog.controller;

import com.joylink.catalog.CoverStorage;
import com.joylink.shared.web.RequestIdFilter;
import com.joylink.shared.web.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
@Tag(name = "目录管理")
@SecurityRequirement(name = "sessionCookie")
public class CoverController {
    private final CoverStorage covers;

    @Schema(requiredProperties = "coverUrl")
    public record CoverView(String coverUrl) {}

    @Operation(operationId = "uploadGameCover", summary = "上传游戏封面",
            description = "仅管理员；有效 JPG/PNG，最大 5 MiB，宽高各不超过 4096 像素。返回公开资源路径，供保存游戏资料时引用。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "上传成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", ref = "#/components/responses/Error403")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "413", ref = "#/components/responses/Error413")
    @PostMapping(value = "/api/admin/game-covers", consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<CoverView> upload(@RequestPart MultipartFile file, HttpServletRequest request) throws IOException {
        return ApiResponse.ok(new CoverView(covers.upload(file.getBytes())), RequestIdFilter.requestId(request));
    }
}
