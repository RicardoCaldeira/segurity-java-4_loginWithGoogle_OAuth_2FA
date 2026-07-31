package br.com.forum_hub.domain.autenticacao;

public record DadosToken(String tokenAcesso, String refreshToken, boolean verificacaoPendente) {

    public DadosToken(String tokenAcesso, String refreshToken) {
        this(tokenAcesso, refreshToken, false);
    }
}
