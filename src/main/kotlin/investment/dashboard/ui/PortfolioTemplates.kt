package investment.dashboard.ui

import investment.dashboard.model.Fiscality
import investment.dashboard.model.Investment
import investment.dashboard.model.InvestmentHolder
import java.math.BigDecimal
import java.util.*
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * Pre-configured templates for common French investment vehicles.
 *
 * Each template provides sensible defaults for rates, fiscality, and ceilings
 * to help users quickly set up their portfolio.
 */
object PortfolioTemplates {

    /**
     * Describes a portfolio template with metadata and a factory method.
     */
    data class Template(
        val id: String,
        val name: String,
        val description: String,
        val typicalRate: BigDecimal,
        val rateLabel: String,
        val ceiling: Long?,
        val ceilingLabel: String,
        val taxDescription: String,
        val fiscality: Fiscality,
        val advice: String,
    )

    // Current Livret A rate as of August 2026 (set by French government, valid until Jan 2027)
    // History: 3% → 2.5% → 2.4% → 1.7% → 1.5% → 1.7% (Aug 2026)
    private val LIVRET_A_RATE = BigDecimal("0.017") // 1.7%

    // PEA/PEA-PME: no guaranteed rate, user-specified expected return
    private val PEA_DEFAULT_RATE = BigDecimal("0.07") // 7% expected

    // French social charges (prélèvements sociaux) on investment gains
    // Increased from 17.2% to 18.6% on January 1, 2026 (CSG 9.2% → 10.6%)
    private val SOCIAL_CHARGES_RATE = BigDecimal("0.186") // 18.6% (2026+)

    // Flat tax (PFU - Prélèvement Forfaitaire Unique) for early withdrawal
    // 31.4% from 2026 (12.8% IR + 18.6% PS), was 30% in 2025
    private val FLAT_TAX_RATE = BigDecimal("0.314") // 31.4% (2026+)

    val livretA = Template(
        id = "livret_a",
        name = "Livret A",
        description = "French regulated savings account. Tax-free, guaranteed rate, funds available anytime. Ideal for emergency fund.",
        typicalRate = LIVRET_A_RATE,
        rateLabel = "Current rate: 1.7% (Aug 2026 – Jan 2027)",
        ceiling = 22_950_00, // €22,950 in centimes
        ceilingLabel = "Ceiling: €22,950",
        taxDescription = "[OK] Totally tax-free (no income tax, no social charges)",
        fiscality = Fiscality(emptyList()), // No taxes
        advice = "Recommended: 3-6 months of expenses as emergency fund. Rate is set by the French government and revised twice a year (Feb & Aug). Current rate: 1.7% since Aug 2026.",
    )

    val pea = Template(
        id = "pea",
        name = "PEA",
        description = "Plan d'Épargne en Actions. Tax-advantaged stock investment plan. After 5 years, only social charges (18.6%) on gains.",
        typicalRate = PEA_DEFAULT_RATE,
        rateLabel = "Expected return: ~7% (stocks, variable)",
        ceiling = 150_000_00, // €150,000 in centimes
        ceilingLabel = "Ceiling: €150,000",
        taxDescription = "[!] Before 5 years: 31.4% flat tax. After 5 years: 18.6% social charges only (2026+).",
        fiscality = Fiscality(
            listOf(
                Fiscality.Tax(UUID.randomUUID(), "Prélèvements sociaux", SOCIAL_CHARGES_RATE)
            )
        ),
        advice = "Recommended for long-term investing (5+ years). Invest in ETFs (e.g., MSCI World) for diversification. Withdrawals before 5 years close the plan. Social charges increased to 18.6% in 2026 (was 17.2%).",
    )

    val peaPme = Template(
        id = "pea_pme",
        name = "PEA-PME",
        description = "Variant of PEA for SME/ETI investments. Same tax advantages. Combined PEA + PEA-PME ceiling: €225,000 total.",
        typicalRate = PEA_DEFAULT_RATE,
        rateLabel = "Expected return: ~7% (stocks, variable)",
        ceiling = 225_000_00, // €225,000 in centimes (combined with PEA)
        ceilingLabel = "Ceiling: €225,000 (combined with PEA)",
        taxDescription = "[!] Same as PEA: 31.4% before 5 years, 18.6% after (2026+).",
        fiscality = Fiscality(
            listOf(
                Fiscality.Tax(UUID.randomUUID(), "Prélèvements sociaux", SOCIAL_CHARGES_RATE)
            )
        ),
        advice = "Use for French/European SME stocks. Combined PEA + PEA-PME payments cannot exceed €225,000 total. Social charges: 18.6% after 5 years (2026+).",
    )

    val all: List<Template> = listOf(livretA, pea, peaPme)

    /**
     * Creates an InvestmentHolder from a template with user-provided parameters.
     */
    fun createHolder(
        template: Template,
        holderName: String,
        investmentName: String,
        amountCentimes: Int,
        interestRate: BigDecimal,
        openedDate: Instant,
    ): InvestmentHolder {
        val investment = Investment(
            id = UUID.randomUUID(),
            name = investmentName,
            amount = amountCentimes,
            date = openedDate,
            start = openedDate,
            duration = Duration.INFINITE,
            interestRate = interestRate,
        )

        return when (template.id) {
            "livret_a" -> InvestmentHolder.Single(template.fiscality, investment)
            else -> InvestmentHolder.Multiple(
                id = UUID.randomUUID(),
                name = holderName,
                opened = openedDate,
                fiscality = template.fiscality,
                investments = listOf(investment),
            )
        }
    }
}
