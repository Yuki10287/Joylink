package com.joylink.shared.config;

import com.joylink.shared.web.response.ErrorResponse;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.util.Map;
import java.util.Set;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class OpenApiConfiguration {
    @Bean
    OpenAPI joyLinkOpenApi() {
        var components = new Components()
                .addSecuritySchemes("sessionCookie", new SecurityScheme().type(SecurityScheme.Type.APIKEY)
                        .in(SecurityScheme.In.COOKIE).name("JSESSIONID")
                        .description("登录成功后由服务器设置，浏览器随同源请求自动携带；角色和对象归属由服务端校验。"))
                .addParameters("CsrfToken", new Parameter().in("header").name("X-XSRF-TOKEN").required(true)
                        .schema(new StringSchema())
                        .description("先 GET /api/auth/csrf，再将 XSRF-TOKEN Cookie 的值放入此请求头；登录后需重新获取。"));
        ModelConverters.getInstance(true).readAll(ErrorResponse.class).forEach(components::addSchemas);
        Map.of(
                "400", "参数格式或字段校验失败；具体原因见 code，字段问题见 errors。",
                "401", "会话未登录、已失效，或登录凭据错误。",
                "403", "角色无权操作，或 CSRF 凭据缺失、无效。",
                "404", "资源不存在，或不属于当前用户可访问的范围。",
                "409", "业务条件冲突；具体原因见 code 和接口说明。",
                "413", "上传文件或请求体超过大小限制。",
                "415", "请求体媒体类型不受支持，请使用接口声明的媒体类型。",
                "500", "未预期的服务端错误。",
                "503", "服务暂不可用或邮件结果核实失败。"
        ).forEach((status, description) -> components.addResponses("Error" + status,
                new ApiResponse().description(description).content(new Content().addMediaType("application/json",
                        new MediaType().schema(new Schema<>().$ref("#/components/schemas/ErrorResponse"))))));
        return new OpenAPI().components(components).info(new Info()
                .title("JoyLink API").version("1.3")
                .description("""
                        Switch 游戏卡带租赁平台业务接口。
                        使用 Session Cookie 认证；公开接口无需登录，顾客和管理员接口按各操作说明授权。
                        POST、PUT、DELETE 等写操作均校验 CSRF，包括注册和登录。
                        成功响应固定包含 code、message、data、requestId；无业务数据时 data 为 null。
                        错误响应另含 errors，非字段校验错误时为空数组；requestId 与 X-Request-Id 响应头一致。
                        BIGINT 业务编号按十进制字符串传递，前端不要转换为 Number；服务端内部仍使用 Long。
                        响应金额为固定两位小数的元字符串，时间为无时区后缀的 ISO 8601 北京时间字符串。
                        406 无法满足 Accept 时允许空响应体；不使用 204。
                        """));
    }

    @Bean
    OpenApiCustomizer commonApiContract() {
        return api -> {
            // Void 泛型没有可推导的属性类型；本项目的无数据成功响应固定输出 null。
            Schema<?> emptyResponse = api.getComponents().getSchemas().get("ApiResponseVoid");
            emptyResponse.getProperties().put("data", new Schema<>().types(Set.of("null")).description("该操作无业务数据，固定返回 null。"));
            // Swagger 的 nullable 枚举会漏掉 enum 中的 null，导致 3.1 Schema 拒绝实际空值。
            for (Schema<?> model : api.getComponents().getSchemas().values()) {
                if (model.getProperties() == null) continue;
                for (Schema<?> property : model.getProperties().values()) {
                    if (property.getTypes() != null && property.getTypes().contains("null")
                            && property.getEnum() != null && !property.getEnum().contains(null)) {
                        property.addEnumItemObject(null);
                    }
                }
            }
            api.getPaths().forEach((path, item) -> {
                if (!path.startsWith("/api/")) return;
                item.readOperationsMap().forEach((method, operation) -> {
                    // 对外字符串 ID 的正数约束由 pattern 表达，不能携带 Long 的数值下界。
                    if (operation.getParameters() != null) {
                        operation.getParameters().forEach(parameter -> {
                            var schema = parameter.getSchema();
                            if (schema != null && Set.of("string").equals(schema.getTypes())) {
                                schema.setExclusiveMinimumValue(null);
                            }
                        });
                    }
                    var responses = operation.getResponses();
                    responses.putIfAbsent("500", new ApiResponse().$ref("#/components/responses/Error500"));
                    if (operation.getRequestBody() != null
                            || operation.getParameters() != null && !operation.getParameters().isEmpty()) {
                        responses.putIfAbsent("400", new ApiResponse().$ref("#/components/responses/Error400"));
                    }
                    if (operation.getRequestBody() != null) {
                        responses.putIfAbsent("415", new ApiResponse().$ref("#/components/responses/Error415"));
                    }
                    if (operation.getSecurity() != null && !operation.getSecurity().isEmpty()) {
                        responses.putIfAbsent("401", new ApiResponse().$ref("#/components/responses/Error401"));
                    }
                    if (Set.of(PathItem.HttpMethod.POST, PathItem.HttpMethod.PUT, PathItem.HttpMethod.DELETE,
                            PathItem.HttpMethod.PATCH).contains(method)) {
                        operation.addParametersItem(new Parameter().$ref("#/components/parameters/CsrfToken"));
                        responses.putIfAbsent("403", new ApiResponse().$ref("#/components/responses/Error403"));
                    }
                });
            });
        };
    }
}
