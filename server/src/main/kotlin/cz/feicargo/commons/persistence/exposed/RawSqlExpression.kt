package cz.feicargo.commons.persistence.exposed

import org.jetbrains.exposed.v1.core.Expression
import org.jetbrains.exposed.v1.core.QueryBuilder

/** SQL výraz vložený do dotazu tak, jak je (např. složitější `ORDER BY CASE …`). */
class RawSqlExpression(
    private val sql: String,
) : Expression<String>() {
    override fun toQueryBuilder(queryBuilder: QueryBuilder) {
        queryBuilder.append(sql)
    }
}
