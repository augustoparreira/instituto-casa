package br.edu.unespar.trabalho.service;

import br.edu.unespar.trabalho.dao.EquipeTecnicaDAO;
import br.edu.unespar.trabalho.model.EquipeTecnica;
import br.edu.unespar.trabalho.model.EquipeTecnicaDTO;

public class AuthServiceImpl implements AuthService {

    private EquipeTecnicaDAO equipeTecnicaDAO;

    public AuthServiceImpl() {
        this.equipeTecnicaDAO = new EquipeTecnicaDAO();
    }

    @Override
    public EquipeTecnicaDTO autenticar(String login, String senha) throws Exception {
        // Autenticação real acessando o banco via DAO (sem backdoor)
        EquipeTecnica usuario = equipeTecnicaDAO.autenticar(login, senha);

        if (usuario != null) {
            return new EquipeTecnicaDTO(
                    usuario.getCpf(),
                    usuario.getLogin(),
                    usuario.getNomeCompleto(),
                    usuario.getCargoFuncao(),
                    usuario.getNivelAcesso(), usuario.getVersaoSessao(),
                    PoliticaPermissoes.efetivas(usuario.getNivelAcesso(), usuario.getPermissoesIndividuais())
            );
        }

        return null;
    }
}
