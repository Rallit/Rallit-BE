package com.rallit.global.config;

import com.rallit.domain.auth.model.LoginTarget;
import com.rallit.domain.auth.service.TokenSessionService;
import com.rallit.global.security.authentication.AuthRequestMatchers;
import com.rallit.global.security.authentication.BearerAuthenticationFilter;
import com.rallit.global.security.authentication.CookieBoundaryFilter;
import com.rallit.global.security.authentication.SecurityErrorWriter;
import com.rallit.global.security.authentication.UserDetailsService;
import com.rallit.global.security.cookie.AuthCookieManager;
import com.rallit.global.security.jwt.*;
import com.rallit.global.security.oauth2.*;
import java.util.*;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.client.registration.*;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestRedirectFilter;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.web.*;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.context.NullSecurityContextRepository;
import org.springframework.web.cors.*;

@Configuration
@EnableConfigurationProperties({AuthProperties.class, GoogleOAuthProperties.class})
public class SecurityConfig {
  @Bean
  ClientRegistrationRepository clientRegistrations(
      AuthProperties p, GoogleOAuthProperties google, Environment environment) {
    google.validateTokenAndUserInfoUris(environment);
    var builder =
        ClientRegistration.withRegistrationId("kakao")
            .clientId(p.kakaoClientId())
            .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
            .redirectUri(p.kakaoRedirectUri())
            .authorizationUri(
                p.kakaoAuthorizationUri() == null
                    ? "https://kauth.kakao.com/oauth/authorize"
                    : p.kakaoAuthorizationUri())
            .tokenUri(
                p.kakaoTokenUri() == null
                    ? "https://kauth.kakao.com/oauth/token"
                    : p.kakaoTokenUri())
            .userInfoUri(
                p.kakaoUserInfoUri() == null
                    ? "https://kapi.kakao.com/v2/user/me"
                    : p.kakaoUserInfoUri())
            .userNameAttributeName("id")
            .scope("account_email", "profile_nickname")
            .clientName("Kakao");
    if (p.kakaoClientSecret() != null && !p.kakaoClientSecret().isBlank())
      builder
          .clientSecret(p.kakaoClientSecret())
          .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_POST);
    else builder.clientAuthenticationMethod(ClientAuthenticationMethod.NONE);
    return new InMemoryClientRegistrationRepository(builder.build(), googleRegistration(google));
  }

  private ClientRegistration googleRegistration(GoogleOAuthProperties properties) {
    var builder =
        org.springframework.security.config.oauth2.client.CommonOAuth2Provider.GOOGLE
            .getBuilder("google")
            .clientId(properties.clientId())
            .clientSecret(properties.clientSecret())
            .redirectUri(properties.redirectUri())
            .scope("openid", "email", "profile")
            .issuerUri("https://accounts.google.com");
    if (properties.authorizationUri() != null)
      builder.authorizationUri(properties.authorizationUri());
    if (properties.tokenUri() != null) builder.tokenUri(properties.tokenUri());
    if (properties.jwkSetUri() != null) builder.jwkSetUri(properties.jwkSetUri());
    if (properties.userInfoUri() != null) builder.userInfoUri(properties.userInfoUri());
    return builder.build();
  }

  private void common(
      HttpSecurity http,
      LoginTarget target,
      AuthProperties p,
      JwtTokenService jwt,
      TokenSessionService sessions,
      UserDetailsService userDetailsService,
      AuthCookieManager cookies,
      SecurityErrorWriter errors)
      throws Exception {
    http.addFilterAfter(
        new CookieBoundaryFilter(target, p, cookies, errors),
        org.springframework.web.filter.CorsFilter.class);
    http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .securityContext(s -> s.securityContextRepository(new NullSecurityContextRepository()))
        .requestCache(AbstractHttpConfigurer::disable)
        .formLogin(AbstractHttpConfigurer::disable)
        .httpBasic(AbstractHttpConfigurer::disable)
        .csrf(AbstractHttpConfigurer::disable)
        .cors(
            s ->
                s.configurationSource(
                    r -> {
                      var c = new CorsConfiguration();
                      c.setAllowedOrigins(p.origins(target == LoginTarget.ADMIN));
                      c.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
                      c.setAllowedHeaders(
                          List.of("Content-Type", "Authorization", "X-Requested-With"));
                      c.setAllowCredentials(true);
                      return c;
                    }))
        .exceptionHandling(
            s ->
                s.authenticationEntryPoint((r, response, e) -> errors.write(response, 401))
                    .accessDeniedHandler(errors::denied))
        .addFilterBefore(
            new BearerAuthenticationFilter(target, jwt, sessions, userDetailsService, errors),
            AnonymousAuthenticationFilter.class);
  }

  @Bean
  @Order(1)
  SecurityFilterChain admin(
      HttpSecurity http,
      AuthProperties p,
      JwtTokenService jwt,
      TokenSessionService sessions,
      UserDetailsService userDetailsService,
      AuthCookieManager cookies,
      SecurityErrorWriter errors)
      throws Exception {
    common(http, LoginTarget.ADMIN, p, jwt, sessions, userDetailsService, cookies, errors);
    return http.securityMatcher("/api/v1/admin/**")
        .authorizeHttpRequests(
            a ->
                a.requestMatchers("/api/v1/admin/auth/refresh", "/api/v1/admin/auth/logout")
                    .permitAll()
                    .requestMatchers("/api/v1/admin/me")
                    .hasRole("ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/v1/admin/courts/{courtId}/thumbnail/uploads",
                        "/api/v1/admin/courts/{courtId}/thumbnail/uploads/{uploadId}/complete")
                    .hasRole("ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/v1/admin/payments")
                    .hasRole("ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/v1/admin/payments/*/confirm",
                        "/api/v1/admin/payments/*/reject")
                    .hasRole("ADMIN")
                    .anyRequest()
                    .denyAll())
        .build();
  }

  @Bean
  @Order(2)
  SecurityFilterChain service(
      HttpSecurity http,
      AuthProperties p,
      JwtTokenService jwt,
      TokenSessionService sessions,
      UserDetailsService userDetailsService,
      AuthCookieManager cookies,
      SecurityErrorWriter errors,
      ClientRegistrationRepository clients,
      RedisAuthorizationRequestRepository requests,
      OAuthLoginHandlers handlers,
      Environment environment)
      throws Exception {
    common(http, LoginTarget.SERVICE, p, jwt, sessions, userDetailsService, cookies, errors);
    http.addFilterBefore(
        new org.springframework.web.filter.OncePerRequestFilter() {
          @Override
          protected void doFilterInternal(
              jakarta.servlet.http.HttpServletRequest r,
              jakarta.servlet.http.HttpServletResponse response,
              jakarta.servlet.FilterChain chain)
              throws jakarta.servlet.ServletException, java.io.IOException {
            if (AuthRequestMatchers.isLogin(r)
                && LoginTarget.fromParameter(r.getParameter("target")).isEmpty()) {
              errors.write(response, 400);
              return;
            }
            chain.doFilter(r, response);
          }
        },
        OAuth2AuthorizationRequestRedirectFilter.class);
    http.oauth2Login(
        o ->
            o.authorizationEndpoint(
                    a ->
                        a.authorizationRequestResolver(
                                new PurposeAuthorizationRequestResolver(clients, p))
                            .authorizationRequestRepository(requests))
                .redirectionEndpoint(r -> r.baseUri("/api/v1/auth/*/callback"))
                .authorizedClientRepository(new NoStoreAuthorizedClientRepository())
                .successHandler(handlers::success)
                .failureHandler(handlers::authenticationFailure)
                .withObjectPostProcessor(
                    new ObjectPostProcessor<OAuth2AuthorizationRequestRedirectFilter>() {
                      @Override
                      public <T extends OAuth2AuthorizationRequestRedirectFilter> T postProcess(
                          T filter) {
                        filter.setAuthenticationFailureHandler(handlers::authorizationRequestFailure);
                        return filter;
                      }
                    }));
    configureServiceAuthorization(http, environment);
    return http.build();
  }

  private void configureServiceAuthorization(HttpSecurity http, Environment environment)
      throws Exception {
    if (environment.acceptsProfiles(Profiles.of("local | prod"))) {
      http.authorizeHttpRequests(
          a ->
              a.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html")
                  .permitAll());
    }
    http.authorizeHttpRequests(
        a ->
            a.requestMatchers(
                    "/api/v1/auth/kakao",
                    "/api/v1/auth/kakao/callback",
                    "/api/v1/auth/google",
                    "/api/v1/auth/google/callback",
                    "/api/v1/auth/refresh",
                    "/api/v1/auth/logout",
                    "/actuator/health",
                    "/actuator/health/**")
                .permitAll()
                .requestMatchers("/api/v1/users/me")
                .authenticated()
                .requestMatchers(HttpMethod.POST, "/api/v1/users/me/onboarding")
                .authenticated()
                .requestMatchers(HttpMethod.PUT, "/api/v1/users/me/profile", "/api/v1/users/me/preferences",
                    "/api/v1/users/me/proposal-setting")
                .authenticated()
                .requestMatchers(HttpMethod.GET, "/api/v1/users/nickname-availability")
                .authenticated()
                .requestMatchers(HttpMethod.GET, "/api/v1/users/players",
                    "/api/v1/users/players/recent", "/api/v1/users/{userId}/profile",
                    "/api/v1/users/{userId}/hosted-matches")
                .authenticated()
                .requestMatchers(HttpMethod.GET, "/api/v1/users/{userId}/profile-image/url")
                .authenticated()
                .requestMatchers(HttpMethod.POST, "/api/v1/users/me/profile-image/uploads",
                    "/api/v1/users/me/profile-image/uploads/{uploadId}/complete")
                .authenticated()
                .requestMatchers(HttpMethod.DELETE, "/api/v1/users/me/profile-image")
                .authenticated()
                .requestMatchers(HttpMethod.GET, "/api/v1/users/me/favorite-areas",
                    "/api/v1/users/me/saved-times", "/api/v1/users/me/recent-conditions",
                    "/api/v1/users/me/favorite-players", "/api/v1/users/me/account",
                    "/api/v1/users/me/refund-account")
                .authenticated()
                .requestMatchers(HttpMethod.PUT, "/api/v1/users/me/favorite-areas/{areaCode}",
                    "/api/v1/users/me/favorite-players/{userId}",
                    "/api/v1/users/me/recent-conditions", "/api/v1/users/me/refund-account")
                .authenticated()
                .requestMatchers(HttpMethod.POST, "/api/v1/users/me/saved-times")
                .authenticated()
                .requestMatchers(HttpMethod.DELETE, "/api/v1/users/me/favorite-areas/{areaCode}",
                    "/api/v1/users/me/favorite-players/{userId}",
                    "/api/v1/users/me/saved-times/{savedTimeId}", "/api/v1/users/me/refund-account")
                .authenticated()
                .requestMatchers(HttpMethod.GET, "/api/v1/cities", "/api/v1/cities/{cityCode}/areas")
                .authenticated()
                .requestMatchers(HttpMethod.GET, "/api/v1/courts/{courtId}/thumbnail/url", "/api/v1/courts/search")
                .authenticated()
                .requestMatchers(HttpMethod.POST, "/api/v1/courts", "/api/v1/matches",
                    "/api/v1/host/reservation-scans/uploads", "/api/v1/host/reservation-scans")
                .authenticated()
                .requestMatchers(HttpMethod.GET, "/api/v1/matches", "/api/v1/matches/{matchId}",
                    "/api/v1/matches/recommendations", "/api/v1/matches/*/result")
                .authenticated()
                .requestMatchers(HttpMethod.GET, "/api/v1/rankings", "/api/v1/rankings/me",
                    "/api/v1/rankings/previous", "/api/v1/rankings/{userId}")
                .authenticated()
                .requestMatchers(HttpMethod.POST, "/api/v1/matches/*/result/games",
                    "/api/v1/matches/*/result/reports")
                .authenticated()
                .requestMatchers(HttpMethod.PUT, "/api/v1/matches/*/result/games/*",
                    "/api/v1/matches/*/result/attendances/*")
                .authenticated()
                .requestMatchers(HttpMethod.DELETE, "/api/v1/matches/*/result/games/*",
                    "/api/v1/matches/*/result/attendances/*")
                .authenticated()
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/v1/matches/*/applications",
                    "/api/v1/host/matches/*/applications/*/accept",
                    "/api/v1/host/matches/*/applications/*/reject",
                    "/api/v1/host/matches/*/applications/*/cancel-rejection",
                    "/api/v1/host/matches/*/cancel",
                    "/api/v1/host/matches/*/extend-recruitment",
                    "/api/v1/host/matches/*/confirm")
                .authenticated()
                .requestMatchers(HttpMethod.GET, "/api/v1/match-requests", "/api/v1/match-requests/{id}",
                    "/api/v1/match-requests/{id}/results")
                .authenticated()
                .requestMatchers(HttpMethod.POST, "/api/v1/match-requests")
                .authenticated()
                .requestMatchers(HttpMethod.DELETE, "/api/v1/match-requests/{id}")
                .authenticated()
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/host/matches",
                    "/api/v1/host/matches/*/applications",
                    "/api/v1/users/me/applications",
                    "/api/v1/users/me/applications/closed",
                    "/api/v1/users/me/matches/finished", "/api/v1/users/me/matches/past",
                    "/api/v1/users/me/proposals/received",
                    "/api/v1/users/me/proposals/sent",
                    "/api/v1/users/me/notifications", "/api/v1/web-push/public-key",
                    "/api/v1/applications/*")
                .authenticated()
                .requestMatchers(HttpMethod.POST, "/api/v1/applications/*/cancel",
                    "/api/v1/applications/*/payment-info", "/api/v1/applications/*/report-payment")
                .authenticated()
                .requestMatchers(HttpMethod.POST, "/api/v1/proposals", "/api/v1/proposals/*/accept",
                    "/api/v1/proposals/*/reject",
                    "/api/v1/proposals/*/cancel-rejection")
                .authenticated()
                .requestMatchers(HttpMethod.PUT, "/api/v1/notifications/*/read",
                    "/api/v1/users/me/push-subscriptions", "/api/v1/applications/*/depositor-name")
                .authenticated()
                .requestMatchers(HttpMethod.DELETE, "/api/v1/users/me/push-subscriptions/{subscriptionId}")
                .authenticated()
                .anyRequest()
                .denyAll());
  }
}
