package com.bytehonor.sdk.framework.server.web.response;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.bytehonor.sdk.concept.applet.response.JsonResponse;
import com.bytehonor.sdk.framework.server.web.constant.StandardCode;

/**
 * 响应包装测试：普通返回值包成 code=0，空返回值要能与「系统错误」区分开。
 * <p>
 * 这两个分支决定了前端拿到的是「空数据」还是「服务端炸了」，混淆会导致前端把正常空结果当故障处理。
 * </p>
 */
public class ResponseConverterTest {

    @Test
    public void normalBodyShouldWrapWithOkCode() {
        JsonResponse<?> response = ResponseConverter.convert("hello");

        assertEquals(StandardCode.OK, response.getCode());
        assertEquals("hello", response.getData());
    }

    @Test
    public void collectionBodyShouldKeepDataAsIs() {
        List<String> body = List.of("a", "b");

        JsonResponse<?> response = ResponseConverter.convert(body);

        assertEquals(StandardCode.OK, response.getCode());
        assertEquals(body, response.getData());
    }

    @Test
    public void nullBodyShouldReportMethodReturnNull() {
        // 空返回不是系统故障，必须与 error() 区分；否则前端无法判断是该重试还是该提示无数据
        JsonResponse<?> response = ResponseConverter.convert(null);

        assertNotNull(response);
        assertEquals(StandardCode.INTERNAL_ERROR, response.getCode());
        assertEquals("METHOD_RETURN_NULL", response.getMessage());
    }
}
