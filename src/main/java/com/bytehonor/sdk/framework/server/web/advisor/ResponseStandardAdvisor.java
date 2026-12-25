package com.bytehonor.sdk.framework.server.web.advisor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

import com.bytehonor.sdk.framework.server.annotation.ResponseNotWrap;
import com.bytehonor.sdk.framework.server.web.response.ResponseConverter;

/**
 * @author lijianqiang
 *
 */
@ControllerAdvice
public final class ResponseStandardAdvisor implements ResponseBodyAdvice<Object> {

    private static final Logger LOG = LoggerFactory.getLogger(ResponseStandardAdvisor.class);

    private static final Class<ResponseNotWrap> IGNORE = ResponseNotWrap.class;

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        if (returnType.hasMethodAnnotation(IGNORE)) {
            return false;
        }
        // 仅包装具备 JSON 写出能力的转换器；String / byte[] / Resource 等原始响应不包装
        return AdvisorSupport.isJsonConverter(converterType);
    }

    @Override
    public final Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType selectedContentType,
            Class<? extends HttpMessageConverter<?>> selectedConverterType, ServerHttpRequest request,
            ServerHttpResponse response) {

        if (LOG.isDebugEnabled()) {
            LOG.debug("MediaType: {}", selectedContentType);
        }

        // 已是错误响应（BasicErrorController、ResponseEntity 4xx/5xx 等）：不包装、不改状态码
        if (AdvisorSupport.statusCode(response) >= 400) {
            return body;
        }

        // 统一JsonResponse格式，在ResponseInterceptor中解包
//        if (request.getHeaders().containsKey(WebServerConstants.X_FEIGN)) {
//            if (LOG.isDebugEnabled()) {
//                LOG.debug("Feign request, uri:{}", request.getURI().getPath());
//            }
//            return body;
//        }

        if (body == null) {
            LOG.error("BODY NULL, uri{}", request.getURI().getPath());
            response.setStatusCode(HttpStatus.UNPROCESSABLE_CONTENT);
            return ResponseConverter.bodyNull();
        }

        if (MediaType.TEXT_HTML.equals(selectedContentType)) {
            LOG.info("TEXT_HTML, uri{}", request.getURI().getPath());
            return body;
        }

        if (returnType.hasMethodAnnotation(IGNORE)) {
            LOG.info("ResponseNotWrap, uri{}", request.getURI().getPath());
            return body;
        }

        // 强制修改http状态头为200
        response.setStatusCode(HttpStatus.OK);

        // 结果统一转换
        return ResponseConverter.convert(body);
    }
}
