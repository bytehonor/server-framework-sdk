package com.bytehonor.sdk.framework.server.web.advisor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseBody;

import com.bytehonor.sdk.concept.applet.response.JsonResponse;
import com.bytehonor.sdk.framework.server.exception.ErrorConverter;
import com.bytehonor.sdk.framework.server.web.constant.StandardCode;

/**
 * 全局异常处理：保持 HTTP 200 + JsonResponse 信封契约，显式指定响应类型为
 * {@code application/json}（避免 Accept: text/html 时内容协商失败落到 500 Whitelabel 页）。
 * <p>
 * 日志分级：业务错误 / 4xx 只记录 warn（消息，不打堆栈）；框架错误 / 5xx 记录 error 并打印堆栈。
 * </p>
 *
 * @author lijianqiang
 *
 */
@ControllerAdvice
public class GlobalExceptionAdvisor {

    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionAdvisor.class);

    @ResponseBody
    @ExceptionHandler(value = Exception.class)
    public final ResponseEntity<JsonResponse<?>> globalErrorHandler(Exception ex) {
        JsonResponse<?> body = ErrorConverter.convert(ex);
        Integer code = body.getCode();
        if (code != null && (code.intValue() == StandardCode.FRAMEWORK_ERROR || code.intValue() >= 500)) {
            LOG.error("globalErrorHandler, code:{}, message:{}", code, body.getMessage(), ex);
        } else {
            LOG.warn("globalErrorHandler, code:{}, message:{}", code, body.getMessage());
        }
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(body);
    }

}
