# 🔑 Login com Google OAuth — Fluxo completo

**1. Criar credenciais no Google Cloud**
Acesse https://cloud.google.com → Menu → APIs e Serviços → Credenciais → Criar Credenciais → ID Cliente OAuth → tipo "App Web". Informe o nome da aplicação e a URI de redirecionamento (ex: `http://localhost:8080/login/google/autorizado`).

**2. Guardar client id e client secret**
Após criar, o Google gera um `client_id` e um `client_secret`. Guarde os dois em variáveis de ambiente (nunca hardcoded).

**3. Rota que redireciona o usuário para o Google**
Retorna `302 FOUND` com a URL de login do Google no header `Location`.

```java
@RestController
@RequestMapping("/login/google")
public class LoginGoogleController {

    private final LoginGoogleService loginGoogleService;

    public LoginGoogleController(LoginGoogleService loginGoogleService) {
        this.loginGoogleService = loginGoogleService;
    }

    @GetMapping
    public ResponseEntity<Void> redirecionar() {
        String url = loginGoogleService.gerarUrlRedirecionamento();
        var headers = new HttpHeaders();
        headers.setLocation(URI.create(url));
        return new ResponseEntity<>(headers, HttpStatus.FOUND);
    }
}
```

**4. Montar a URL de autorização**
Precisa do `client_id`, do `redirect_uri` (o mesmo cadastrado no passo 1), do `scope` desejado e do `response_type=code`.

```java
@Service
public class LoginGoogleService {

    @Value("${google.oauth.client.id}")
    private String clientId;

    private static final String REDIRECT_URI = "http://localhost:8080/login/google/autorizado";

    public String gerarUrlRedirecionamento() {
        return "https://accounts.google.com/o/oauth2/v2/auth"
                + "?client_id=" + clientId
                + "&redirect_uri=" + REDIRECT_URI
                + "&scope=https://www.googleapis.com/auth/userinfo.email"
                + "&response_type=code";
    }
}
```

**5. Rota de callback (`/autorizado`)**
O Google redireciona de volta com um `code`. A aplicação troca esse `code` por um `id_token`, extrai o e-mail do próprio token (sem precisar de outra chamada HTTP), valida no banco e devolve `accessToken` + `refreshToken`.

```java
@GetMapping("/autorizado")
public ResponseEntity<DadosToken> autenticarUsuarioOAuth(@RequestParam String code) {
    String email = loginGoogleService.obterEmail(code);

    Usuario usuario = usuarioRepository.findByEmailIgnoreCaseAndVerificadoTrueAndAtivoTrue(email)
            .orElseThrow();

    Authentication authentication = new UsernamePasswordAuthenticationToken(usuario, null, usuario.getAuthorities());
    SecurityContextHolder.getContext().setAuthentication(authentication);

    String tokenAcesso = tokenService.gerarToken((Usuario) authentication.getPrincipal());
    String refreshToken = tokenService.gerarRefreshToken((Usuario) authentication.getPrincipal());

    return ResponseEntity.ok(new DadosToken(tokenAcesso, refreshToken));
}
```

```java
// LoginGoogleService
public String obterEmail(String code) {
    String idToken = obterToken(code);
    DecodedJWT decodedJWT = JWT.decode(idToken);
    return decodedJWT.getClaim("email").asString();
}

private String obterToken(String code) {
    var resposta = restClient.post()
            .uri("https://oauth2.googleapis.com/token")
            .contentType(MediaType.APPLICATION_JSON)
            .accept(MediaType.APPLICATION_JSON)
            .body(Map.of(
                    "code", code,
                    "client_id", clientId,
                    "client_secret", clientSecret,
                    "redirect_uri", REDIRECT_URI,
                    "grant_type", "authorization_code"))
            .retrieve()
            .body(Map.class);

    return resposta.get("id_token").toString();
}
```

---

## 🔍 Principal diferença para o login com GitHub

- **Google** devolve um **`id_token` (JWT)**: o e-mail já vem dentro do próprio token, então basta **decodificá-lo localmente** (`JWT.decode`) — não é feita nenhuma chamada extra à API do Google.
- **GitHub** devolve um **`access_token` opaco**: é preciso usar esse token para fazer **uma segunda chamada HTTP** à API do GitHub (`/user/emails`) e só aí obter o e-mail do usuário.

Resumindo: Google → 1 chamada + decodifica token. GitHub → 2 chamadas (token + dados do usuário).
