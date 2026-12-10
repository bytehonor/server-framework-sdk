package com.bytehonor.sdk.framework.server.web.request;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class RequestFieldPairTest {

    private static final Logger LOG = LoggerFactory.getLogger(RequestFieldPairTest.class);

    @Test
    public void test() {
        String field = "create_at";
        String opt = "gt";
        String raw1 = field + RequestFieldPair.SPL + opt;
        RequestFieldPair modle1 = RequestFieldPair.parse(raw1);

        LOG.info("1 field:{}, opt:{}", modle1.getField(), modle1.getOpt());
        boolean isOk1 = field.equals(modle1.getField()) && opt.equals(modle1.getOpt());

        RequestFieldPair modle2 = RequestFieldPair.parse(field);

        LOG.info("2 field:{}, opt:{}", modle2.getField(), modle2.getOpt());
        boolean isOk2 = field.equals(modle2.getField()) && RequestFieldPair.EQ.equals(modle2.getOpt());

        assertTrue(isOk1 && isOk2, "*test*");
    }

    /**
     * 单字符列名 + 操作符必须能正确拆开：曾经分隔符位置要求大于 1，会把整串当列名。
     */
    @Test
    public void singleCharColumnShouldSplitOperator() {
        RequestFieldPair pair = RequestFieldPair.parse("x" + RequestFieldPair.SPL + "eq");

        assertTrue("x".equals(pair.getField()) && "eq".equals(pair.getOpt()), "*singleCharColumn*");
    }

    /**
     * 无分隔符时整串作为列名，操作符取默认等值。
     */
    @Test
    public void withoutSeparatorShouldUseDefaultOperator() {
        RequestFieldPair pair = RequestFieldPair.parse("name");

        assertTrue("name".equals(pair.getField()) && RequestFieldPair.EQ.equals(pair.getOpt()), "*withoutSeparator*");
    }
}
