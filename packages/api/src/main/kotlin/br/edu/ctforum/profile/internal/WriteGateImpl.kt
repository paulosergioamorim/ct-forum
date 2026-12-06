package br.edu.ctforum.profile.internal

import br.edu.ctforum.profile.WriteGate
import br.edu.ctforum.shared.ProblemWriter
import br.edu.ctforum.shared.RequestPaths
import org.springframework.stereotype.Component

@Component
class WriteGateImpl(
    private val profiles: ProfileServiceImpl,
    private val problems: ProblemWriter,
    private val paths: RequestPaths,
) : WriteGate {
    override fun filter() = WriteGateFilter(profiles, problems, paths)
}
