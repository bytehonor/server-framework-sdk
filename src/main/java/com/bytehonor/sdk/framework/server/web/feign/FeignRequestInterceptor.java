package com.bytehonor.sdk.framework.server.web.feign;

import com.bytehonor.sdk.framework.lang.core.StringKit;
import com.bytehonor.sdk.framework.server.context.ServerContext;
import com.bytehonor.sdk.framework.server.web.constant.ServerFeignConstants;

import feign.RequestInterceptor;
import feign.RequestTemplate;

/**
 * Feign 请求拦截器：为出站请求附加调用方节点标识（X-Server）。
 * <p>
 * 节点上下文尚未初始化（id 为空）时不附加，避免发出空头。
 * </p>
 * 
 * @author lijianqiang
 */
public class FeignRequestInterceptor implements RequestInterceptor {

    @Override
    public void apply(RequestTemplate template) {
        String server = ServerContext.self().getId();
        if (StringKit.isEmpty(server)) {
            return;
        }
        template.header(ServerFeignConstants.X_SERVER, server);
    }
}
