package com.guslarz.invoicewatcher.userregistration.impl;

import com.guslarz.invoicewatcher.userregistration.impl.properties.RegistrationProperties;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Import;

@AutoConfiguration
@EnableConfigurationProperties(RegistrationProperties.class)
@Import({
  RegistrationService.class,
  RegistrationController.class,
  RegistrationSecurity.class,
  RegistrationLoginHandler.class,
  RegistrationErrors.class,
  RequestSizeFilter.class
})
public class RegistrationAutoConfiguration {}
