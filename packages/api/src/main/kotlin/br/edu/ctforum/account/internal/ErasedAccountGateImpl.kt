package br.edu.ctforum.account.internal

import br.edu.ctforum.account.ErasedAccountGate
import br.edu.ctforum.shared.ProblemWriter
import org.springframework.stereotype.Component

@Component
class ErasedAccountGateImpl(
    private val deletions: AccountDeletionRepository,
    private val problems: ProblemWriter,
) : ErasedAccountGate {
    override fun filter() = ErasedAccountFilter(deletions, problems)
}
