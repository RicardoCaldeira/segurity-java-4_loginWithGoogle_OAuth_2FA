# 🔑 Cadastro com Google OAuth — Fluxo completo

**1. Atualizar o OAuth Client já existente (não criar um novo)**
Diferente do fluxo do GitHub, no Google não é necessário criar um novo Client OAuth: basta **reaproveitar o cliente já criado** para o login, adicionando o escopo de perfil e uma nova redirect URI.

**1.1 Adicionar o escopo de perfil**
- No Google Cloud Console, vá em **"APIs e serviços" > "Credenciais"**.
- Clique no ID do Cliente OAuth já existente para editar.
- Role até **"Tela de Consentimento OAuth"** e clique em **"Editar"**.
- Na aba **"Escopos"**, clique em **"Adicionar escopo"**.
- Selecione a segunda opção (**`.../auth/userinfo.profile` e `.../auth/userinfo.email`**).
- Clique em **Salvar e Continuar** até finalizar.

**1.2 Adicionar a nova Redirect URI**
- Volte para **"APIs e serviços" > "Credenciais"** e clique no mesmo ID do Cliente OAuth.
- Role até **"URIs de Redirecionamento Autorizados"**.
- Clique em **"Adicionar URI"** e informe:

```
http://localhost:8080/login/google/registro-autorizado
```

- Clique em **Salvar**.

Com isso, o mesmo `client_id`/`client_secret` do login passa a valer também para o cadastro.

---

**2. Rota que redireciona o usuário para o Google (cadastro)**
Assim como no login, retorna `302 FOUND` com a URL de autorização no header `Location` — mas apontando para a rota de callback de registro.

```java
@GetMapping("/registro")
public ResponseEntity<Void> redirecionarGoogleRegistro(){
    var url = loginGoogleService.gerarUrlRegistro();

    var headers = new HttpHeaders();
    headers.setLocation(URI.create(url));

    return new ResponseEntity<>(headers, HttpStatus.FOUND);
}
```

**3. Montar a URL de autorização do registro**
Usa o **mesmo `clientId`** do login, mas com uma **`redirectUriRegistro`** própria e um **escopo extra** (`userinfo.profile`, além de `userinfo.email`), necessário para obter o nome do usuário e não só o e-mail.

```java
private static final String REDIRECT_URI_REGISTRO = "http://localhost:8080/login/google/registro-autorizado";

public String gerarUrlRegistro() {
    return "https://accounts.google.com/o/oauth2/v2/auth" +
            "?client_id=" + clientId +
            "&redirect_uri=" + REDIRECT_URI_REGISTRO +
            "&scope=https://www.googleapis.com/auth/userinfo.email" +
            "%20https://www.googleapis.com/auth/userinfo.profile" +
            "&response_type=code";
}
```

**4. Trocar o `code` pelo `id_token` reaproveitando `obterToken`**
O método privado `obterToken` passa a receber a `uri` de redirecionamento como parâmetro, já que login e cadastro usam redirect URIs diferentes.

```java
private String obterToken(String code, String uri) {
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
```

**5. Extrair os dados do usuário a partir do `id_token`**
Como o escopo `userinfo.profile` foi adicionado, o `id_token` decodificado passa a trazer também a claim `name`. Com email e nome em mãos, montamos um `DadosCadastroUsuario` — a senha é gerada aleatoriamente, já que o usuário nunca vai digitá-la (o acesso sempre será via Google).

```java
public DadosCadastroUsuario obterDadosOAuth(String code) {
    var token = obterToken(code, REDIRECT_URI_REGISTRO);

    var decodedJWT = JWT.decode(token);
    var email = decodedJWT.getClaim("email").asString();
    var senha = UUID.randomUUID().toString();
    var nomeCompleto = decodedJWT.getClaim("name").asString();
    var nomeUsuario = email.split("@")[0]; // pega a parte que vem antes do '@' no email

    return new DadosCadastroUsuario(email, senha, nomeCompleto, nomeUsuario, null, null);
}
```

**6. Rota de callback do cadastro (`/registro-autorizado`)**
Recebe o `code`, obtém os dados do usuário, cadastra e já autentica devolvendo `accessToken` + `refreshToken` — sem exigir um segundo passo de verificação por e-mail.

```java
@GetMapping("/registro-autorizado")
public ResponseEntity<DadosToken> registrarUsuarioOAuth(@RequestParam String code){
    var dadosUsuario = loginGoogleService.obterDadosOAuth(code);
    var usuario = usuarioService.cadastrarVerificado(dadosUsuario);

    var authentication = new UsernamePasswordAuthenticationToken(usuario, null, usuario.getAuthorities());
    SecurityContextHolder.getContext().setAuthentication(authentication);

    String tokenAcesso = tokenService.gerarToken((Usuario) authentication.getPrincipal());
    String refreshToken = tokenService.gerarRefreshToken((Usuario) authentication.getPrincipal());

    return ResponseEntity.ok(new DadosToken(tokenAcesso, refreshToken, false));
}
```

**7. Cadastrar o usuário já verificado (`UsuarioService`)**
Diferente do cadastro tradicional (`cadastrar`), que salva o usuário como não verificado e dispara um e-mail de confirmação, o cadastro via Google **dispensa esse passo**: como o Google já confirmou o e-mail do usuário, chamamos `usuario.verificar()` antes de salvar, ativando a conta imediatamente.

```java
@Transactional
public Usuario cadastrarVerificado(DadosCadastroUsuario dados) {
    var senhaCriptografada = passwordEncoder.encode(dados.senha());

    var perfil = perfilRepository.findByNome(PerfilNome.ESTUDANTE);
    var usuario = new Usuario(dados, senhaCriptografada, perfil);
    usuario.verificar();

    return usuarioRepository.save(usuario);
}
```

**8. Sinalizar no `DadosToken` que não há verificação pendente**
Para os fluxos tradicionais (cadastro por formulário) o front precisa saber se ainda existe uma etapa de verificação de e-mail pendente. Adicionamos um terceiro campo, `verificacaoPendente`, mantendo o construtor de 2 argumentos (usado no login comum e no refresh token) com valor padrão `false`.

```java
public record DadosToken(String tokenAcesso, String refreshToken, boolean verificacaoPendente) {

    public DadosToken(String tokenAcesso, String refreshToken) {
        this(tokenAcesso, refreshToken, false);
    }
}
```

No cadastro via Google, esse campo é enviado explicitamente como `false`, já que a conta é criada e ativada na mesma requisição.

---

## 🔍 Principal diferença para o cadastro tradicional (formulário)

- **Cadastro tradicional**: `UsuarioService.cadastrar` salva o usuário com `verificado = false` e `ativo = false`, e dispara um e-mail com link de confirmação — o usuário só consegue logar depois de clicar no link.
- **Cadastro via Google**: `UsuarioService.cadastrarVerificado` já chama `usuario.verificar()` antes de salvar, pois o e-mail já foi confirmado pelo próprio Google — o usuário recebe `accessToken` e `refreshToken` na hora, sem passos extras.

## 🔍 Reaproveitamento do fluxo de login com Google

- O **`client_id`/`client_secret`** são os mesmos usados no login — não é necessário criar um segundo OAuth Client no Google Cloud.
- O método `obterToken` passou a receber a `redirect_uri` como parâmetro, permitindo reutilizá-lo tanto para `/autorizado` (login) quanto para `/registro-autorizado` (cadastro).
- O escopo de cadastro é maior (`userinfo.email` + `userinfo.profile`), pois além do e-mail agora também precisamos do nome do usuário para preencher o `DadosCadastroUsuario`.
