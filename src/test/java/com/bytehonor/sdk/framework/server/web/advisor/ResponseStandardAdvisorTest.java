package com.bytehonor.sdk.framework.server.web.advisor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bytehonor.sdk.concept.applet.response.JsonResponse;
import com.bytehonor.sdk.framework.server.annotation.ResponseNotWrap;
import com.bytehonor.sdk.framework.server.annotation.ResponseWrap;
import com.bytehonor.sdk.framework.server.web.constant.StandardCode;

public class ResponseStandardAdvisorTest {

    public static class Payload {
        private String name = "demo";

        public String getName() {
            return name;
        }
    }

    public static class DemoController {
        public Payload payload() {
            return new Payload();
        }

        public String text() {
            return "x";
        }

        @ResponseNotWrap
        public String raw() {
            return "x";
        }
    }

    public static class BeautifyController {
        @ResponseWrap
        public Payload payload() {
            return new Payload();
        }

        public Payload plain() {
            return new Payload();
        }
    }

    @RestController
    static class MockController {

        @RequestMapping("/wechat/login")
        public String login() {
            return "redirect:https://www.bytehonor.cn";
        }

        @RequestMapping("/payload")
        public Payload payload() {
            return new Payload();
        }

        @RequestMapping("/missing")
        public ResponseEntity<Map<String, Object>> missing() {
            Map<String, Object> body = new LinkedHashMap<String, Object>();
            body.put("status", 404);
            body.put("error", "Not Found");
            return ResponseEntity.status(404).body(body);
        }
    }

    private static MethodParameter returnType(Class<?> controller, String method, Class<?>... argTypes)
            throws Exception {
        Method m = controller.getMethod(method, argTypes);
        return new MethodParameter(m, -1);
    }

    private Object write(Object body, MethodParameter param, MockHttpServletResponse mockResponse,
            MediaType contentType) {
        ServletServerHttpRequest request = new ServletServerHttpRequest(new MockHttpServletRequest("GET", "/demo"));
        ServletServerHttpResponse response = new ServletServerHttpResponse(mockResponse);
        return new ResponseStandardAdvisor().beforeBodyWrite(body, param, contentType,
                JacksonJsonHttpMessageConverter.class, request, response);
    }

    @Test
    public void supportsShouldRejectNonJsonConverter() throws Exception {
        ResponseStandardAdvisor advisor = new ResponseStandardAdvisor();

        assertFalse(advisor.supports(returnType(DemoController.class, "payload"), StringHttpMessageConverter.class));
        assertFalse(advisor.supports(returnType(DemoController.class, "text"), StringHttpMessageConverter.class));
        assertTrue(advisor.supports(returnType(DemoController.class, "payload"), JacksonJsonHttpMessageConverter.class));
    }

    @Test
    public void supportsShouldRespectResponseNotWrap() throws Exception {
        ResponseStandardAdvisor advisor = new ResponseStandardAdvisor();

        assertFalse(advisor.supports(returnType(DemoController.class, "raw"), JacksonJsonHttpMessageConverter.class));
    }

    @Test
    public void beautifyAdvisorShouldRequireResponseWrapAndJsonConverter() throws Exception {
        ResponseBeautifyAdvisor advisor = new ResponseBeautifyAdvisor();

        assertTrue(advisor.supports(returnType(BeautifyController.class, "payload"),
                JacksonJsonHttpMessageConverter.class));
        assertFalse(advisor.supports(returnType(BeautifyController.class, "payload"),
                StringHttpMessageConverter.class));
        assertFalse(advisor.supports(returnType(BeautifyController.class, "plain"),
                JacksonJsonHttpMessageConverter.class));
    }

    @Test
    public void normalBodyShouldBeWrapped() throws Exception {
        MockHttpServletResponse mockResponse = new MockHttpServletResponse();
        Payload body = new Payload();

        Object result = write(body, returnType(DemoController.class, "payload"), mockResponse,
                MediaType.APPLICATION_JSON);

        assertTrue(result instanceof JsonResponse);
        assertEquals(Integer.valueOf(StandardCode.OK), ((JsonResponse<?>) result).getCode());
        assertEquals(body, ((JsonResponse<?>) result).getData());
        assertEquals(200, mockResponse.getStatus());
    }

    @Test
    public void errorStatusResponseShouldBeLeftUntouched() throws Exception {
        MockHttpServletResponse mockResponse = new MockHttpServletResponse();
        mockResponse.setStatus(404);
        Payload body = new Payload();

        Object result = write(body, returnType(DemoController.class, "payload"), mockResponse,
                MediaType.APPLICATION_JSON);

        assertSame(body, result);
        assertEquals(404, mockResponse.getStatus());
    }

    @Test
    public void nullBodyShouldReportMethodReturnNull() throws Exception {
        MockHttpServletResponse mockResponse = new MockHttpServletResponse();

        Object result = write(null, returnType(DemoController.class, "payload"), mockResponse,
                MediaType.APPLICATION_JSON);

        assertTrue(result instanceof JsonResponse);
        assertEquals("METHOD_RETURN_NULL", ((JsonResponse<?>) result).getMessage());
        assertEquals(422, mockResponse.getStatus());
    }

    @Test
    public void stringEndpointShouldReturnRawStringRegardlessOfAccept() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new MockController())
                .setControllerAdvice(new ResponseStandardAdvisor(), new GlobalExceptionAdvisor())
                .build();

        for (String accept : new String[] { "*/*", "text/html", "application/json" }) {
            MvcResult result = mockMvc.perform(get("/wechat/login").header("Accept", accept)).andReturn();
            assertEquals(200, result.getResponse().getStatus(), "Accept=" + accept);
            assertEquals("redirect:https://www.bytehonor.cn", result.getResponse().getContentAsString(),
                    "Accept=" + accept);
        }
    }

    @Test
    public void pojoEndpointShouldStillBeWrapped() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new MockController())
                .setControllerAdvice(new ResponseStandardAdvisor(), new GlobalExceptionAdvisor())
                .build();

        MvcResult result = mockMvc.perform(get("/payload").header("Accept", "application/json")).andReturn();
        String content = result.getResponse().getContentAsString();

        assertEquals(200, result.getResponse().getStatus());
        assertTrue(content.contains("\"code\":0"), content);
        assertTrue(content.contains("\"data\":{\"name\":\"demo\"}"), content);
        assertTrue(content.contains("\"message\":\"success\""), content);
    }

    @Test
    public void errorResponseEntityShouldKeepStatusAndBody() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new MockController())
                .setControllerAdvice(new ResponseStandardAdvisor(), new GlobalExceptionAdvisor())
                .build();

        MvcResult result = mockMvc.perform(get("/missing").header("Accept", "application/json")).andReturn();
        String content = result.getResponse().getContentAsString();

        assertEquals(404, result.getResponse().getStatus());
        assertTrue(content.contains("\"status\":404"), content);
        assertFalse(content.contains("\"code\":0"), content);
    }
}
