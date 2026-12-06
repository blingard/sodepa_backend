package com.sodepa.erp.user.application.usecase;

import com.sodepa.erp.user.application.inputs.PageUsersInput;
import com.sodepa.erp.utils.UseCase;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.user.application.outputs.UserOutput;
import com.sodepa.erp.user.infrastructure.adapter.UserAdapter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Cas d'utilisation pour paginer les utilisateurs.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class GetPageUsersUseCase implements UseCase<PageUsersInput, PageRecord<UserOutput>> {

    private final UserAdapter userAdapter;

    @Override
    public PageRecord<UserOutput> execute(PageUsersInput input) {
        log.info("Récupération de la page d'utilisateurs");
        return userAdapter.getPage(input.pageable(), input.nature());
    }
}
