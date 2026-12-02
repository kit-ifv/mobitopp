package edu.kit.ifv.integration
import edu.kit.ifv.populationsynthesis.rules.Rule
import edu.kit.ifv.populationsynthesis.rules.RuleSet
import edu.kit.ifv.populationsynthesis.rules.measurement.LogicIdentifier
import edu.kit.ifv.populationsynthesis.rules.provider.RuleProvider
import edu.kit.ifv.populationsynthesis.rules.toRuleSet
import edu.kit.ifv.populationsynthesis.synthesis.RuleBasedPopulationSynthesis

class TrivialSynthesis<AREA, H>(private val targets: List<H>, private val areas: Collection<AREA> = emptyList()) :
    RuleBasedPopulationSynthesis<AREA, H> {

    override val ruleProvider: RuleProvider<AREA, H> = object : RuleProvider<AREA, H> {
        override fun get(target: AREA, logicIdentifier: LogicIdentifier): Rule<H>? = null

        override fun getAllRules(): Map<AREA, RuleSet<H>> = emptyMap()

        override fun getRules(target: AREA): RuleSet<H> = emptySet<Rule<H>>().toRuleSet()
    }

    /** Each target in exactly one area, distributed round robin over [areas]. */
    override fun synthesizeAll(): Map<AREA, List<H>> {
        val areaList = areas.toList()
        if (areaList.isEmpty()) return emptyMap()
        return targets.withIndex().groupBy({ areaList[it.index % areaList.size] }, { it.value })
    }

    override fun synthesize(targetAreas: Collection<AREA>): Map<AREA, List<H>> = targetAreas.associateWith {
        targets.toMutableList()
    }
}
