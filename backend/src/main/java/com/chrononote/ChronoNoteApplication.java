package com.chrononote;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.chrononote.**.mapper")
public class ChronoNoteApplication {

    public static void main(String[] args) {
        SpringApplication.run(ChronoNoteApplication.class, args);
    }
}
