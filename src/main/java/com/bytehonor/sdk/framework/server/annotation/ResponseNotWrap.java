package com.bytehonor.sdk.framework.server.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 直接输出响应，不用标准格式包装。
 * <p>
 * 仅对标注它的方法生效（{@code @Target(METHOD)}），不要标注在类上：响应包装 Advice 通过
 * {@code MethodParameter.hasMethodAnnotation} 判断，类级注解不会被识别。
 * </p>
 * 
 * @author lijianqiang
 *
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface ResponseNotWrap {

}
