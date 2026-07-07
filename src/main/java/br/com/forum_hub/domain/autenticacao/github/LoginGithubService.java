package br.com.forum_hub.domain.autenticacao.github;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Service
public class LoginGithubService {

    @Value("${github.client.id}")
    private String clientId;

    @Value("${github.client.secret}")
    private String clientSecret;

    private final String REDIRECT_URI = "http://localhost:8080/login/github/autorizado";

    private final RestClient  restClient;

    public LoginGithubService(RestClient.Builder restClientBuilder) {
        this.restClient = restClientBuilder.build();
    }

    public String gerarUrlRedirecionamento() {
        return "https://github.com/login/oauth/authorize" + "?client_id=" + clientId + "&redirect_uri=" + REDIRECT_URI +
                "&scope=read:user,user:email";
    }

    public String obterToken(String code) {
        // chamada ao GitHub para trocar o código pelo token de acesso
        return restClient.post()
                .uri("https://github.com/login/oauth/access_token")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .body(Map.of("client_id", clientId, "client_secret",
                        clientSecret, "code", code, "redirect_uri", REDIRECT_URI))
                .retrieve()
                .body(String.class);
    }
}
