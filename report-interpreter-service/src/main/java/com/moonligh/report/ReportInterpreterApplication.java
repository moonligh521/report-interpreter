package com.moonligh.report;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** 报告解读服务启动入口。 */
@SpringBootApplication
@ConfigurationPropertiesScan
@MapperScan(basePackages = "com.moonligh.report", annotationClass = org.apache.ibatis.annotations.Mapper.class)
public class ReportInterpreterApplication {

    /** 启动 Spring。 */
    public static void main(String[] args) {
        // 启动应用
        SpringApplication.run(ReportInterpreterApplication.class, args);
    }
}
