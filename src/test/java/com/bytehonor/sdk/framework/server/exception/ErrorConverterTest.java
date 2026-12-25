package com.bytehonor.sdk.framework.server.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.HttpRequestMethodNotSupportedException;

import com.bytehonor.sdk.concept.applet.exception.StandardException;
import com.bytehonor.sdk.concept.applet.response.JsonResponse;
import com.bytehonor.sdk.framework.server.web.constant.StandardCode;

public class ErrorConverterTest {

    private static final Logger LOG = LoggerFactory.getLogger(ErrorConverterTest.class);

    @Test
    public void testFormat() {
        try {
            throw new SpringServerException("测试");
        } catch (Exception e) {
            LOG.info("format:{}", ErrorConverter.format(e));
        }
    }

    @Test
    public void businessExceptionShouldKeepCodeAndMessage() {
        JsonResponse<?> response = ErrorConverter.convert(new StandardException(3001, "余额不足"));

        assertEquals(Integer.valueOf(3001), response.getCode());
        assertEquals("余额不足", response.getMessage());
    }

    @Test
    public void businessExceptionWithZeroCodeShouldNotBeTreatedAsSuccess() {
        // 线上 AliyunOssController 失败时抛 CommonBasicServerException(0, "done")，code=0 是 OK，不能被当成成功
        JsonResponse<?> response = ErrorConverter.convert(new StandardException(0, "done"));

        assertEquals(Integer.valueOf(StandardCode.BAD_REQUEST), response.getCode());
        assertEquals("done", response.getMessage());
    }

    @Test
    public void illegalArgumentShouldMapToBadRequestWithMessage() {
        JsonResponse<?> response = ErrorConverter.convert(new IllegalArgumentException("unsupported operator: eqt"));

        assertEquals(Integer.valueOf(StandardCode.BAD_REQUEST), response.getCode());
        assertEquals("unsupported operator: eqt", response.getMessage());
    }

    @Test
    public void springMvcErrorResponseShouldKeepStatusCodeWithReasonPhrase() {
        JsonResponse<?> response = ErrorConverter
                .convert(new HttpRequestMethodNotSupportedException("PATCH"));

        assertEquals(Integer.valueOf(405), response.getCode());
        assertEquals("METHOD_NOT_ALLOWED", response.getMessage());
    }

    @Test
    public void unexpectedExceptionShouldHideInternalMessage() {
        JsonResponse<?> response = ErrorConverter.convert(new RuntimeException("SELECT password FROM tbl_user failed"));

        assertEquals(Integer.valueOf(StandardCode.FRAMEWORK_ERROR), response.getCode());
        assertEquals("SYSTEM_ERROR", response.getMessage());
        assertFalse(response.getMessage().contains("SELECT"));
    }
}
