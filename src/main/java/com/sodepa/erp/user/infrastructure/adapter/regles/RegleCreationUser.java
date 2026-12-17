package com.sodepa.erp.user.infrastructure.adapter.regles;

import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.Ressemblance;
import com.sodepa.erp.user.application.inputs.CreateUserInput;
import com.sodepa.erp.user.infrastructure.adapter.UserAdapter;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import org.springframework.beans.factory.ObjectFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Création d'un compte hors employé : fin d'accès renseignée et future (refus
 * sous son champ). L'e-mail est unique en base ({@code utilisateurs.email}) :
 * un compte de même e-mail est un doublon certain, qui ne se force pas.
 * L'identifiant de connexion ({@code prénom.nom}) est attribué à la création réelle.
 */
@Component
public class RegleCreationUser implements RegleDeCreation<CreateUserInput> {

    public static final String TYPE = "USER";

    private final ObjectFactory<UserAdapter> comptes;
    private final UserRepository repository;

    /** L'adaptateur applique cette règle : il n'est résolu qu'à l'usage. */
    public RegleCreationUser(ObjectFactory<UserAdapter> comptes, UserRepository repository) {
        this.comptes = comptes;
        this.repository = repository;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(CreateUserInput f, Constats constats) {
        comptes.getObject().controlerCreation(f, constats);
    }

    @Override
    public Optional<CleDoublon> cle(CreateUserInput f) {
        return Optional.of(CleDoublon.certaine("email", "e-mail", CleMetier.de(f.email())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        return RegleDeCreation.existants(TYPE, repository.memeEmail(cle.valeur()));
    }
}
