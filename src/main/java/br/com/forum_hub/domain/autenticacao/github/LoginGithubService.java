package br.com.forum_hub.domain.autenticacao.github;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Service
public class LoginGithubService {

    @Value("${github.oauth.client.id}")
    private String clientId;

    @Value("${github.oauth.client.secret}")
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

    private String obterToken(String code) {
        // chamada ao GitHub para trocar o código pelo token de acesso
        var resposta = restClient.post()
                .uri("https://github.com/login/oauth/access_token")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .body(Map.of("client_id", clientId, "client_secret",
                        clientSecret, "code", code, "redirect_uri", REDIRECT_URI))
                .retrieve()
                .body(Map.class);

        return resposta.get("access_token").toString();
    }

    public String obterEmail(String code) {
        String token = obterToken(code);

        var headers = new HttpHeaders();
        headers.setBearerAuth(token);
        var resposta = restClient.get()
                .uri("https://api.github.com/user/emails")
                .headers(httpHeaders -> httpHeaders.addAll(headers))
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(DadosEmail[].class);

        for(DadosEmail dados : resposta){
            if(dados.primary() && dados.verified()){
                return dados.email();
            }
        }

       return null;

    }
}
