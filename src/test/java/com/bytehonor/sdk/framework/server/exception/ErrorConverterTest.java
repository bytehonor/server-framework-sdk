package com.bytehonor.sdk.framework.server.exception;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ErrorConverterTest {

    private static final Logger LOG = LoggerFactory.getLogger(ErrorConverterTest.class);
    
    @Test
    public void testFormat() {
        try {
            throw new SpringServerException("测试");
        } catch(Exception e) {
            LOG.info("format:{}", ErrorConverter.format(e));
        }
    }

}
