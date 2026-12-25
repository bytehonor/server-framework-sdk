package com.bytehonor.sdk.framework.server.exception;

import org.springframework.beans.TypeMismatchException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.ServletRequestBindingException;

import com.bytehonor.sdk.concept.applet.exception.StandardException;
import com.bytehonor.sdk.concept.applet.response.JsonResponse;
import com.bytehonor.sdk.framework.server.web.constant.StandardCode;

/**
 * @author lijianqiang
 *
 */
public class ErrorConverter {

    public static JsonResponse<?> convert(Exception e) {
        if (e == null) {
            return error();
        }
        // 业务异常：保留业务错误码与业务消息；code<=0（如误用 OK=0）归一为 BAD_REQUEST，避免被当成成功
        if (e instanceof StandardException) {
            StandardException standard = (StandardException) e;
            int code = standard.getCode();
            if (code <= StandardCode.OK) {
                code = StandardCode.BAD_REQUEST;
            }
            return JsonResponse.error(code, defaultMessage(standard.getMessage(), "BUSINESS_ERROR"));
        }
        // 参数校验 / 框架用法错误：保留校验消息
        if (e instanceof IllegalArgumentException || e instanceof SpringServerException) {
            return JsonResponse.error(StandardCode.BAD_REQUEST, defaultMessage(e.getMessage(), "BAD_REQUEST"));
        }
        // Spring MVC 标准异常：保留 HTTP 错误码，消息用状态短语，不透传底层细节
        if (e instanceof ErrorResponse) {
            int code = ((ErrorResponse) e).getStatusCode().value();
            return JsonResponse.error(code, reasonPhrase(code));
        }
        if (e instanceof HttpMessageNotReadableException || e instanceof TypeMismatchException
                || e instanceof ServletRequestBindingException) {
            return JsonResponse.error(StandardCode.BAD_REQUEST, reasonPhrase(StandardCode.BAD_REQUEST));
        }
        // 其余未预期异常：统一框架错误码与通用文案，不透传异常消息
        return error();
    }

    /**
     * Null响应
     * 
     * @return
     */
    public static JsonResponse<?> bodyNull() {
        JsonResponse<Object> jsonResponse = new JsonResponse<Object>();
        jsonResponse.setCode(StandardCode.INTERNAL_ERROR);
        jsonResponse.setMessage("METHOD_RETURN_NULL");
        return jsonResponse;
    }

    /**
     * 系统错误
     * 
     * @return
     */
    public static JsonResponse<?> error() {
        JsonResponse<Object> jsonResponse = new JsonResponse<Object>();
        jsonResponse.setCode(StandardCode.FRAMEWORK_ERROR);
        jsonResponse.setMessage("SYSTEM_ERROR");
        return jsonResponse;
    }

    /**
     * @param e
     * @return
     */
    public static String format(Exception e) {
        StringBuilder sb = new StringBuilder();
        sb.append(e.getMessage());
        return sb.toString();
    }

    public static String formatx(Exception e) {
        StringBuilder sb = new StringBuilder();
        sb.append(e.getClass().getSimpleName()).append(":").append(e.getMessage());
        return sb.toString();
    }

    private static String defaultMessage(String message, String fallback) {
        if (message == null || message.trim().isEmpty()) {
            return fallback;
        }
        return message;
    }

    private static String reasonPhrase(int code) {
        switch (code) {
            case 400:
                return "BAD_REQUEST";
            case 401:
                return "UNAUTHORIZED";
            case 403:
                return "FORBIDDEN";
            case 404:
                return "NOT_FOUND";
            case 405:
                return "METHOD_NOT_ALLOWED";
            case 406:
                return "NOT_ACCEPTABLE";
            case 415:
                return "UNSUPPORTED_MEDIA_TYPE";
            case 422:
                return "UNPROCESSABLE_ENTITY";
            default:
                return code >= 500 ? "INTERNAL_ERROR" : "REQUEST_ERROR";
        }
    }
}
