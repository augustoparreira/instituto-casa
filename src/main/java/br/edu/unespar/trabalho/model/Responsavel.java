package br.edu.unespar.trabalho.model;

import java.time.LocalDate;

public class Responsavel extends Pessoa {
    public record DadosPessoais(long cpf, String nome, LocalDate nascimento, String contato, String email) {}

    private final DadosPessoais dadosOriginais;
    private String parentesco;
    private boolean contatoPrincipal;

    public Responsavel() {
        dadosOriginais = null;
    }

    public Responsavel(DadosPessoais originais) {
        dadosOriginais = java.util.Objects.requireNonNull(originais);
        setCpf(originais.cpf());
        setNomeCompleto(originais.nome());
        setDataNascimento(originais.nascimento());
        setContato(originais.contato());
        setEmail(originais.email());
    }

    public DadosPessoais getDadosOriginais() { return dadosOriginais; }

    public DadosPessoais dadosPessoais() {
        return new DadosPessoais(getCpf(), getNomeCompleto(), getDataNascimento(), getContato(), getEmail());
    }

    public String getParentesco() { return parentesco; }
    public void setParentesco(String parentesco) { this.parentesco = parentesco; }
    public boolean isContatoPrincipal() { return contatoPrincipal; }
    public void setContatoPrincipal(boolean contatoPrincipal) { this.contatoPrincipal = contatoPrincipal; }
}
