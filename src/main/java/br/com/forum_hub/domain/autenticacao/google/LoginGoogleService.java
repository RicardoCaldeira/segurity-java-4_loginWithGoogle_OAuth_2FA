package br.com.forum_hub.domain.autenticacao.google;

import com.auth0.jwt.JWT;
import com.auth0.jwt.interfaces.DecodedJWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Service
public class LoginGoogleService {

    @Value("${google.oauth.client.id}")
    private String clientId;

    @Value("${google.oauth.client.secret}")
    private String clientSecret;

    private final String REDIRECT_URI = "http://localhost:8080/login/google/autorizado";

    private final RestClient  restClient;

    public LoginGoogleService(RestClient.Builder restClientBuilder) {
        this.restClient = restClientBuilder.build();
    }

    public String gerarUrlRedirecionamento() {
        return "https://accounts.google.com/o/oauth2/v2/auth" +
                "?client_id=" + clientId + "&redirect_uri=" + REDIRECT_URI +
                "&scope=https://www.googleapis.com/auth/userinfo.email&response_type=code";
    }

    private String obterToken(String code) {
        // chamada ao Google para trocar o código pelo token de acesso
        var resposta = restClient.post()
                .uri("https://oauth2.googleapis.com/token")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .body(Map.of("code", code,
                        "client_id", clientId,
                        "client_secret", clientSecret,
                        "redirect_uri", REDIRECT_URI,
                        "grant_type", "authorization_code"))
                .retrieve()
                .body(Map.class);

        return resposta.get("id_token").toString();
    }

    public String obterEmail(String code) {
        String token = obterToken(code);
        System.out.println(token);

        DecodedJWT decodedJWT = JWT.decode(token);
        return decodedJWT.getClaim("email").asString();

    }
}
