package br.com.forum_hub.domain.autenticacao.google;

import br.com.forum_hub.domain.usuario.DadosCadastroUsuario;
import com.auth0.jwt.JWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.UUID;

@Service
public class LoginGoogleService {

    @Value("${google.oauth.client.id}")
    private String clientId;

    @Value("${google.oauth.client.secret}")
    private String clientSecret;

    private static final String REDIRECT_URI = "http://localhost:8080/login/google/autorizado";
    private static final String REDIRECT_URI_REGISTRO = "http://localhost:8080/login/google/registro-autorizado";

    private final RestClient  restClient;

    public LoginGoogleService(RestClient.Builder restClientBuilder) {
        this.restClient = restClientBuilder.build();
    }

    public String gerarUrlRedirecionamento() {
        return "https://accounts.google.com/o/oauth2/v2/auth" +
                "?client_id=" + clientId + "&redirect_uri=" + REDIRECT_URI +
                "&scope=https://www.googleapis.com/auth/userinfo.email&response_type=code";
    }

    private String obterToken(String code, String uri) {
        // chamada ao Google para trocar o código pelo token de acesso
        var resposta = restClient.post()
                .uri("https://oauth2.googleapis.com/token")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .body(Map.of("code", code, "client_id", clientId,
                        "client_secret", clientSecret, "redirect_uri", uri,
                        "grant_type", "authorization_code"))
                .retrieve()
                .body(Map.class);

        return resposta.get("id_token").toString();
    }

    public String obterEmail(String code){
        var token = obterToken(code, REDIRECT_URI);
        System.out.println(token);

        var decodedJWT = JWT.decode(token);
        System.out.println(decodedJWT.getClaims());

        return decodedJWT.getClaim("email").asString();
    }

    public String gerarUrlRegistro() {
        return "https://accounts.google.com/o/oauth2/v2/auth"+
                "?client_id="+clientId +
                "&redirect_uri="+REDIRECT_URI_REGISTRO +
                "&scope=https://www.googleapis.com/auth/userinfo.email" +
                "%20https://www.googleapis.com/auth/userinfo.profile" +
                "&response_type=code";
    }

    public DadosCadastroUsuario obterDadosOAuth(String code) {
        var token = obterToken(code, REDIRECT_URI_REGISTRO);
        System.out.println(token);

        var decodedJWT = JWT.decode(token);
        var email = decodedJWT.getClaim("email").asString();
        var senha = UUID.randomUUID().toString();
        var nomeCompleto = decodedJWT.getClaim("name").asString();
        var nomeUsuario = email.split("@")[0]; //pega a parte que vem antes do '@' no email

        return new DadosCadastroUsuario(email, senha, nomeCompleto, nomeUsuario, null, null);

    }
}
