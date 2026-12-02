package uk.gov.laa.springboot.sds;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import tools.jackson.databind.ObjectMapper;

@TestConfiguration
class ObjectMapperConfig {

  @Bean
  ObjectMapper objectMapper() {
    return new ObjectMapper();
  }
}
