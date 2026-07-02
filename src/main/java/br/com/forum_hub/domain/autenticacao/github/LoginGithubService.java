package br.com.forum_hub.domain.autenticacao.github;

import org.hibernate.annotations.Parameter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class LoginGithubService {

    @Value("${github.client.id}")
    private String clientId;

    private static final String REDIRECT_URI = "http://localhost:8080/login/github/autorizado";

    public String gerarUrlRedirecionamento() {
        return "https://github.com/login/oauth/authorize" + "?client_id=" + clientId + "&redirect_uri=" + REDIRECT_URI +
                "&scope=read:user,user:email";
    }
}
