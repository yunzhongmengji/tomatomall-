package com.tomatomall;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@MapperScan("com.tomatomall.dao")
@EnableScheduling
@SpringBootApplication
public class TomatomallApplication {

    public static void main(String[] args) {
        SpringApplication.run(TomatomallApplication.class, args);
    }

}
