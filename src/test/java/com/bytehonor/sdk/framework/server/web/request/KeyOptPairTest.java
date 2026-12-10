package com.bytehonor.sdk.framework.server.web.request;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class KeyOptPairTest {

    private static final Logger LOG = LoggerFactory.getLogger(KeyOptPairTest.class);

    @Test
    public void test() {
        String key = "create_at";
        String opt = "gt";
        String raw1 = key + KeyOptPair.SPL + opt;
        KeyOptPair modle1 = KeyOptPair.parse(raw1);

        LOG.info("1 key:{}, opt:{}", modle1.getKey(), modle1.getOpt());
        boolean isOk1 = key.equals(modle1.getKey()) && opt.equals(modle1.getOpt());

        KeyOptPair modle2 = KeyOptPair.parse(key);

        LOG.info("2 key:{}, opt:{}", modle2.getKey(), modle2.getOpt());
        boolean isOk2 = key.equals(modle2.getKey()) && KeyOptPair.EQ.equals(modle2.getOpt());

        assertTrue(isOk1 && isOk2, "*test*");
    }

    /**
     * 单字符列名 + 操作符必须能正确拆开：曾经分隔符位置要求大于 1，会把整串当列名。
     */
    @Test
    public void singleCharColumnShouldSplitOperator() {
        KeyOptPair pair = KeyOptPair.parse("x" + KeyOptPair.SPL + "eq");

        assertTrue("x".equals(pair.getKey()) && "eq".equals(pair.getOpt()), "*singleCharColumn*");
    }

    /**
     * 无分隔符时整串作为列名，操作符取默认等值。
     */
    @Test
    public void withoutSeparatorShouldUseDefaultOperator() {
        KeyOptPair pair = KeyOptPair.parse("name");

        assertTrue("name".equals(pair.getKey()) && KeyOptPair.EQ.equals(pair.getOpt()), "*withoutSeparator*");
    }
}
