package com.guslarz.invoicewatcher.oauth.google.api;

import com.guslarz.invoicewatcher.secret.api.Secret;

/** Credentials used to configure Google sign-in and Gmail consent clients. */
public interface GoogleOauthClientCredentials {
  String clientId();

  Secret clientSecret();
}
