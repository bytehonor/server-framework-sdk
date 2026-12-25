package com.bytehonor.sdk.framework.server.web.controller;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bytehonor.sdk.concept.applet.response.DataList;
import com.bytehonor.sdk.concept.applet.response.DataString;
import com.bytehonor.sdk.framework.server.context.ServerContext;
import com.bytehonor.sdk.framework.server.scheduler.CronPlanScheduler;
import com.bytehonor.sdk.framework.server.scheduler.plan.CronPlanStatus;

/**
 * 注入controller
 * 
 * @author lijianqiang
 *
 */
@RestController
@RequestMapping("/actuator/scheduler")
public class SchedulerController {

    private static final Logger LOG = LoggerFactory.getLogger(SchedulerController.class);

    @GetMapping("/plans")
    public DataList<CronPlanStatus> plans() {
        LOG.info("plans");
        List<CronPlanStatus> list = CronPlanScheduler.plans();
        return DataList.of(list);
    }

    @GetMapping("/detail/{name}")
    public CronPlanStatus detail(@PathVariable("name") String name) {
        LOG.info("detail name:{}", name);
        return CronPlanScheduler.detail(name);
    }

    @GetMapping("/pause/{name}")
    public DataString pause(@PathVariable("name") String name) {
        LOG.info("pause name:{}", name);
        CronPlanScheduler.pause(name);
        return DataString.of(ServerContext.self().getId());
    }

    @GetMapping("/play/{name}")
    public DataString play(@PathVariable("name") String name) {
        LOG.info("play name:{}", name);
        CronPlanScheduler.play(name);
        return DataString.of(ServerContext.self().getId());
    }

    @GetMapping("/run/{name}")
    public DataString run(@PathVariable("name") String name) {
        LOG.info("run name:{}", name);
        CronPlanScheduler.run(name);
        return DataString.of(ServerContext.self().getId());
    }

    @GetMapping("/print/{name}")
    public DataString print(@PathVariable("name") String name) {
        LOG.info("print name:{}", name);
        CronPlanScheduler.print(name);
        return DataString.of(ServerContext.self().getId());
    }
}
