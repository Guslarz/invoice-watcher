package com.guslarz.invoicewatcher.userregistration.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.guslarz.invoicewatcher.dao.userconfiguration.api.service.RegistrationDao;
import com.guslarz.invoicewatcher.oauth.google.api.GoogleOauthClientCredentials;
import com.guslarz.invoicewatcher.oauth.google.api.GoogleOauthService;
import com.guslarz.invoicewatcher.secret.api.Secret;
import com.guslarz.invoicewatcher.secret.api.SecretFactory;
import com.guslarz.invoicewatcher.userregistration.impl.properties.RegistrationProperties;
import java.net.URI;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.client.InMemoryOAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

@ExtendWith(MockitoExtension.class)
class RegistrationSecurityTest {

  @Mock
  private ClientRegistrationRepository registrations;

  @Mock
  private Secret secret;

  @Mock
  private GoogleOauthClientCredentials credentials;

  @Mock
  private RegistrationDao registrationDao;

  @Mock
  private GoogleOauthService google;

  @Mock
  private SecretFactory secrets;

  private static final String PUBLIC_ORIGIN =
      "invoice-watcher.user-registration.public-base-url=https://register.test";

  @Configuration(proxyBeanMethods = false)
  @EnableWebSecurity
  @EnableWebMvc
  static class TestConfiguration {}

  private final WebApplicationContextRunner uut =
      new WebApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(RegistrationAutoConfiguration.class))
          .withUserConfiguration(TestConfiguration.class)
          .withBean(RegistrationDao.class, () -> registrationDao)
          .withBean(GoogleOauthService.class, () -> google)
          .withBean(SecretFactory.class, () -> secrets)
          .withBean(
              OAuth2AuthorizedClientService.class,
              () ->
                  new InMemoryOAuth2AuthorizedClientService(
                      registrations));

  private final WebApplicationContextRunner withCredentials =
      uut.withBean(
          GoogleOauthClientCredentials.class,
          () -> {
            when(secret.getDecrypted()).thenReturn("fixture-client-secret");
            when(credentials.clientId()).thenReturn("fixture-client");
            when(credentials.clientSecret()).thenReturn(secret);
            return credentials;
          });

  @Test
  @DisplayName("REG-001 REG-011: Google login and Gmail consent share the configured client")
  void configuresLoginAndConsentClients() {
    // given
    var runner = withCredentials.withPropertyValues(PUBLIC_ORIGIN);

    // when
    runner.run(
        context -> {
          // then
          assertThat(context).hasNotFailed().hasSingleBean(RegistrationProperties.class);
          var properties = context.getBean(RegistrationProperties.class);
          assertThat(properties.publicBaseUrl()).isEqualTo(URI.create("https://register.test"));
          assertThat(properties.secureCookies()).isTrue();

          var registrations = context.getBean(ClientRegistrationRepository.class);
          var login = registrations.findByRegistrationId("google");
          assertThat(login.getClientId()).isEqualTo("fixture-client");
          assertThat(login.getClientSecret()).isEqualTo("fixture-client-secret");
          assertThat(login.getScopes()).containsExactlyInAnyOrder("openid", "email", "profile");
          assertThat(login.getRedirectUri())
              .isEqualTo("https://register.test/login/oauth2/code/google");

          var consent = registrations.findByRegistrationId("gmail");
          assertThat(consent.getClientId()).isEqualTo("fixture-client");
          assertThat(consent.getClientSecret()).isEqualTo("fixture-client-secret");
          assertThat(consent.getScopes())
              .containsExactlyInAnyOrder("openid", "email", "profile", "https://mail.google.com/");
          assertThat(consent.getRedirectUri())
              .isEqualTo("https://register.test/login/oauth2/code/gmail");
        });
  }

  @Test
  void bindsSecureCookiesOverride() {
    // given
    var runner =
        withCredentials.withPropertyValues(
            PUBLIC_ORIGIN, "invoice-watcher.user-registration.secure-cookies=false");

    // when
    runner.run(
        context -> {
          // then
          assertThat(context).hasNotFailed();
          assertThat(context.getBean(RegistrationProperties.class).secureCookies()).isFalse();
        });
  }

  @Test
  void rejectsMissingPublicBaseUrl() {
    // given
    // when
    uut.withBean(GoogleOauthClientCredentials.class, () -> credentials).run(
        context -> {
          // then
          assertThat(context).hasFailed();
          assertThat(context.getStartupFailure())
              .hasRootCauseInstanceOf(BindValidationException.class)
              .hasStackTraceContaining("publicBaseUrl");
        });
  }

  @Test
  @DisplayName("REG-016: registration requires Google client credentials")
  void rejectsMissingGoogleClientCredentials() {
    // given
    var runner = uut.withPropertyValues(PUBLIC_ORIGIN);

    // when
    runner.run(
        context -> {
          // then
          assertThat(context).hasFailed();
          assertThat(context.getStartupFailure())
              .hasStackTraceContaining(GoogleOauthClientCredentials.class.getName());
        });
  }

  @Test
  @DisplayName("REG-008: APIs require authentication and state changes require CSRF")
  void protectsRequestsAtSecurityBoundary() {
    // given
    withCredentials.withPropertyValues(PUBLIC_ORIGIN).run(
        context -> {
          var mvc =
              MockMvcBuilders.webAppContextSetup(context.getSourceApplicationContext())
                  .apply(springSecurity())
                  .build();
          // when / then
          mvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());
          mvc.perform(post("/api/v1/me/gmail/connect").with(oidcLogin()))
              .andExpect(status().isForbidden());
          mvc.perform(get("/api/csrf")).andExpect(status().isOk());
        });
  }

  @Test
  @DisplayName("REG-003 REG-004: registration API rejects password and custom-server payloads")
  void rejectsUnsupportedCredentialFields() {
    // given
    withCredentials.withPropertyValues(PUBLIC_ORIGIN).run(
        context -> {
          var mvc =
              MockMvcBuilders.webAppContextSetup(context.getSourceApplicationContext())
                  .apply(springSecurity())
                  .build();
          // when / then
          mvc.perform(
                  put("/api/v1/me/configuration")
                      .with(oidcLogin())
                      .with(csrf())
                      .contentType("application/json")
                      .content("{\"version\":0,\"password\":\"secret\",\"folders\":[]}"))
              .andExpect(status().isBadRequest());
          verifyNoInteractions(context.getBean(RegistrationDao.class));
        });
  }
}
