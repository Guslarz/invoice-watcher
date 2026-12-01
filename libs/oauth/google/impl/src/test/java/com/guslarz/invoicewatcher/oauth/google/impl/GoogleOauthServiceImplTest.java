package com.guslarz.invoicewatcher.oauth.google.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.guslarz.invoicewatcher.dao.userconfiguration.api.service.GmailGrantDao;
import com.guslarz.invoicewatcher.oauth.google.api.GmailReconnectionRequiredException;
import com.guslarz.invoicewatcher.oauth.google.impl.properties.GoogleOauthProperties;
import com.guslarz.invoicewatcher.mailconnector.api.mailcredentials.GmailOauthCredentials;
import com.guslarz.invoicewatcher.secret.api.Secret;
import com.guslarz.invoicewatcher.secret.api.SecretFactory;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GoogleOauthServiceImplTest {

  @Mock
  private Secret clientSecret;

  @Mock
  private Secret refreshToken;

  @Mock
  private Secret accessToken;

  @Mock
  private HttpResponse<String> response;

  @Mock
  private GmailGrantDao grants;

  @Mock
  private SecretFactory secrets;

  @Mock
  private HttpClient client;

  private GoogleOauthServiceImpl uut;

  @BeforeEach
  void setUp() {
    uut = new GoogleOauthServiceImpl(
            new GoogleOauthProperties("fixture-client", clientSecret),
            grants,
            secrets,
            client);
  }

  @Test
  @DisplayName("MAIL-014: invalid_grant requires reconnection without changing configuration")
  void marksRevokedGrantWithConditionalRevision() throws Exception {
    // given
    var grant = grant();
    when(grants.findGrant(grant.username(), grant.grantId())).thenReturn(Optional.of(grant));
    response(400, "{\"error\":\"invalid_grant\"}");
    // when
    var failure = catchThrowable(() -> uut.accessToken(grant));
    // then
    assertThat(failure).isInstanceOf(GmailReconnectionRequiredException.class);
    verify(grants)
        .updateGrant(
            eq(grant.username()),
            eq(grant.grantId()),
            eq(4L),
            eq(grant.toBuilder().reconnectRequired(true).build()));
  }

  @Test
  @DisplayName("MAIL-014: provider outages do not invalidate an existing grant")
  void preservesGrantOnTemporaryFailure() throws Exception {
    // given
    var grant = grant();
    when(grants.findGrant(grant.username(), grant.grantId())).thenReturn(Optional.of(grant));
    response(503, "{\"error\":\"temporarily_unavailable\"}");
    // when
    var failure = catchThrowable(() -> uut.accessToken(grant));
    // then
    assertThat(failure).isInstanceOf(IllegalStateException.class);
    verify(grants, never()).updateGrant(any(), any(), ArgumentMatchers.anyLong(), any());
  }

  @Test
  @DisplayName(
      "SECRET-004 SECRET-007 MAIL-011: access tokens are transient and refresh tokens remain"
          + " encrypted")
  void exchangesStoredGrantWithoutReturningItsRefreshToken() throws Exception {
    // given
    var grant = grant();
    when(grants.findGrant(grant.username(), grant.grantId())).thenReturn(Optional.of(grant));
    when(secrets.fromPlaintext("access-token")).thenReturn(accessToken);
    response(200, "{\"access_token\":\"access-token\",\"expires_in\":3600}");
    // when
    var result = uut.accessToken(grant);
    // then
    assertThat(result).isSameAs(accessToken);
    verify(grants, never()).updateGrant(any(), any(), ArgumentMatchers.anyLong(), any());
  }

  private GmailOauthCredentials grant() {
    return new GmailOauthCredentials(
        "user@example.com", "grant", refreshToken, 4, false);
  }

  private void response(int status, String body) throws Exception {
    when(clientSecret.getDecrypted()).thenReturn("client-secret");
    when(refreshToken.getDecrypted()).thenReturn("refresh-token");
    when(response.statusCode()).thenReturn(status);
    when(response.body()).thenReturn(body);
    when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
        .thenReturn(response);
  }
}
