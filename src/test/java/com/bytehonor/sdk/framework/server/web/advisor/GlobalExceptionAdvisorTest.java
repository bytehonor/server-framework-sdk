package com.bytehonor.sdk.framework.server.web.advisor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bytehonor.sdk.concept.applet.exception.StandardException;
import com.bytehonor.sdk.concept.applet.response.JsonResponse;
import com.bytehonor.sdk.framework.server.web.constant.StandardCode;

public class GlobalExceptionAdvisorTest {

    @RestController
    static class BoomController {

        @RequestMapping("/business")
        public String business() {
            throw new StandardException(3001, "余额不足");
        }

        @RequestMapping("/unexpected")
        public String unexpected() {
            throw new RuntimeException("SELECT password FROM tbl_user failed");
        }
    }

    private final GlobalExceptionAdvisor advisor = new GlobalExceptionAdvisor();

    @Test
    public void businessExceptionShouldReturnHttp200JsonEnvelopeWithBusinessCode() {
        ResponseEntity<JsonResponse<?>> entity = advisor
                .globalErrorHandler(new StandardException(3001, "余额不足"));

        assertEquals(200, entity.getStatusCode().value());
        assertEquals(MediaType.APPLICATION_JSON, entity.getHeaders().getContentType());
        assertEquals(Integer.valueOf(3001), entity.getBody().getCode());
        assertEquals("余额不足", entity.getBody().getMessage());
    }

    @Test
    public void unexpectedExceptionShouldReturnFrameworkErrorWithoutLeakingMessage() {
        ResponseEntity<JsonResponse<?>> entity = advisor
                .globalErrorHandler(new RuntimeException("SELECT password FROM tbl_user failed"));

        assertEquals(200, entity.getStatusCode().value());
        assertEquals(MediaType.APPLICATION_JSON, entity.getHeaders().getContentType());
        assertEquals(Integer.valueOf(StandardCode.FRAMEWORK_ERROR), entity.getBody().getCode());
        assertEquals("SYSTEM_ERROR", entity.getBody().getMessage());
        assertFalse(entity.getBody().getMessage().contains("SELECT"));
    }

    @Test
    public void acceptTextHtmlShouldStillReturnJsonEnvelope() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new BoomController())
                .setControllerAdvice(new GlobalExceptionAdvisor(), new ResponseStandardAdvisor())
                .build();

        MvcResult result = mockMvc.perform(get("/business").header("Accept", "text/html")).andReturn();
        String content = result.getResponse().getContentAsString();

        assertEquals(200, result.getResponse().getStatus());
        assertTrue(result.getResponse().getContentType().startsWith(MediaType.APPLICATION_JSON_VALUE),
                result.getResponse().getContentType());
        assertTrue(content.contains("\"code\":3001"), content);
        assertTrue(content.contains("\"message\":\"余额不足\""), content);
    }

    @Test
    public void unexpectedExceptionResponseShouldNotContainOriginalMessage() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new BoomController())
                .setControllerAdvice(new GlobalExceptionAdvisor(), new ResponseStandardAdvisor())
                .build();

        MvcResult result = mockMvc.perform(get("/unexpected").header("Accept", "application/json")).andReturn();
        String content = result.getResponse().getContentAsString();

        assertEquals(200, result.getResponse().getStatus());
        assertTrue(content.contains("\"code\":101"), content);
        assertTrue(content.contains("\"message\":\"SYSTEM_ERROR\""), content);
        assertFalse(content.contains("SELECT"), content);
    }
}
