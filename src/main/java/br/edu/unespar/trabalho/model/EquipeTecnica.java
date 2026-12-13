package br.edu.unespar.trabalho.model;

import java.util.Map;

public class EquipeTecnica extends Pessoa {
    private String login;
    private String senha;
    private String cargoFuncao;
    private String identificadorProfissional;
    private NivelAcesso nivelAcesso;
    private boolean ativo = true;
    private long versaoSessao;
    private Map<Operacao, Boolean> permissoesIndividuais = Map.of();

    public Map<Operacao, Boolean> getPermissoesIndividuais() { return permissoesIndividuais; }
    public void setPermissoesIndividuais(Map<Operacao, Boolean> permissoes) {
        permissoesIndividuais = Map.copyOf(permissoes);
    }

    public boolean isAtivo() { return ativo; }
    public void setAtivo(boolean ativo) { this.ativo = ativo; }
    public long getVersaoSessao() { return versaoSessao; }
    public void setVersaoSessao(long versao) { this.versaoSessao = versao; }

    public String getLogin() { return login; }
    public void setLogin(String login) { this.login = login; }
    public String getSenha() { return senha; }
    public void setSenha(String senha) { this.senha = senha; }
    public String getCargoFuncao() { return cargoFuncao; }
    public void setCargoFuncao(String cargoFuncao) { this.cargoFuncao = cargoFuncao; }
    public String getIdentificadorProfissional() { return identificadorProfissional; }
    public void setIdentificadorProfissional(String identificadorProfissional) {
        this.identificadorProfissional = identificadorProfissional;
    }
    public NivelAcesso getNivelAcesso() { return nivelAcesso; }
    public void setNivelAcesso(NivelAcesso nivelAcesso) { this.nivelAcesso = nivelAcesso; }
}
