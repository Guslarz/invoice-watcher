package com.guslarz.invoicewatcher.userregistration.impl;

import static org.assertj.core.api.Assertions.assertThat;

import com.guslarz.invoicewatcher.dao.userconfiguration.api.service.RegistrationDao;
import com.guslarz.invoicewatcher.oauth.google.api.GoogleOauthService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

@ExtendWith(MockitoExtension.class)
class RegistrationServiceWiringTest {

  @Mock
  private RegistrationDao secondStore;

  @Mock
  private GoogleOauthService google;

  @Mock
  private RegistrationDao firstStore;

  private final ApplicationContextRunner uut =
      new ApplicationContextRunner()
          .withUserConfiguration(RegistrationService.class)
          .withBean(GoogleOauthService.class, () -> google);

  @Test
  @DisplayName("REG-015 USER-010: registration requires its storage interface")
  void rejectsMissingStorage() {
    // given
    // when
    uut.run(
        context -> {
          // then
          assertThat(context).hasFailed();
          assertThat(context.getStartupFailure())
              .hasStackTraceContaining(RegistrationDao.class.getName());
        });
  }

  @Test
  @DisplayName("REG-015 USER-010: registration rejects ambiguous required storage implementations")
  void rejectsAmbiguousStorage() {
    // given
    var runner =
        uut.withBean("firstStore", RegistrationDao.class, () -> firstStore)
            .withBean("secondStore", RegistrationDao.class, () -> secondStore);
    // when
    runner.run(
        context -> {
          // then
          assertThat(context).hasFailed();
          assertThat(context.getStartupFailure())
              .hasStackTraceContaining("NoUniqueBeanDefinitionException")
              .hasStackTraceContaining(RegistrationDao.class.getName());
        });
  }

  @Test
  @DisplayName("REG-015 USER-010: registration composes with its required storage contract")
  void composesRequiredStorage() {
    // given
    var runner = uut.withBean(RegistrationDao.class, () -> firstStore);
    // when
    runner.run(
        context -> {
          // then
          assertThat(context).hasNotFailed().hasSingleBean(RegistrationService.class);
        });
  }
}
