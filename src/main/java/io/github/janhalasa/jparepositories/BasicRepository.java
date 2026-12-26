package io.github.janhalasa.jparepositories;

import io.github.janhalasa.jparepositories.model.PagingParams;
import io.github.janhalasa.jparepositories.model.PredicateAndOrderBuilder;
import io.github.janhalasa.jparepositories.model.PredicateBuilder;
import io.github.janhalasa.jparepositories.model.QueryBuilder;
import io.github.janhalasa.jparepositories.model.QueryParams;
import io.github.janhalasa.jparepositories.model.ResultGraph;
import io.github.janhalasa.jparepositories.select.Select;
import jakarta.persistence.EntityGraph;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaDelete;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.metamodel.Attribute;
import jakarta.persistence.metamodel.SingularAttribute;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Implements support for lambda queries. The most important class of the project.
 * 
 * @param <T> Entity class
 * @author janhalasa
 */
public abstract class BasicRepository<T, P> {

	private Class<T> entityClass;
	private SingularAttribute<? super T, P> pkField;

	private EntityManager em;

	/**
	 * This no-param constructor is here just for CDI. In your code, use the one with parameters.
	 */
	@Deprecated
	protected BasicRepository() {
	}

	protected BasicRepository(
			EntityManager em,
			Class<T> entityClass,
			SingularAttribute<? super T, P> pkField) {
		this.em = em;
		this.entityClass = entityClass;
		this.pkField = pkField;
	}

	protected EntityManager em() {
		return this.em;
	}

	protected Class<T> entityClass() {
		return this.entityClass;
	}

	protected SingularAttribute<? super T, ?> pkField() {
		return this.pkField;
	}

	private Select<T> select(QueryParams<T> queryParams) {
		return select()
				// Select without a where clause returns everything, so a missing query builder must not get through.
				.where(Objects.requireNonNull(queryParams.getQueryBuilder(), "queryBuilder"))
				// Not requested means null, because false would turn off distinct set by the query builder
				// and the detection of joins which repeat entities.
				.distinct(queryParams.isDistinct() ? true : null)
				.fetch(queryParams.getResultGraph());
	}

	protected TypedQuery<T> createQuery(
			QueryBuilder<T> queryBuilder,
			ResultGraph<T> resultGraph) {
		return select(new QueryParams<>(queryBuilder, resultGraph, false)).createQuery();
	}

	protected EntityGraph<T> createEntityGraph(List<? extends Attribute<? super T, ?>> nodesToAdd) {
		EntityGraph<T> eg = em().createEntityGraph(entityClass);
		// By name, because the typed method doesn't accept attributes inherited from a superclass.
		nodesToAdd.forEach(attribute -> eg.addAttributeNodes(attribute.getName()));
		return eg;
	}

	protected List<T> find(QueryBuilder<T> queryBuilder) {
		return find(queryBuilder, null);
	}

	protected List<T> find(QueryBuilder<T> queryBuilder, ResultGraph<T> resultGraph) {
		return createQuery(queryBuilder, resultGraph).getResultList();
	}

	protected List<T> findWhere(PredicateBuilder<T> predicateBuilder) {
		return this.findWhere(new QueryParams<>(predicateBuilder));
	}

	protected List<T> findWhere(PredicateBuilder<T> predicateBuilder, ResultGraph<T> resultGraph) {
		return this.findWhereOrdered(new QueryParams<>(predicateBuilder, resultGraph));
	}

	protected List<T> findWhere(QueryParams<T> queryParameters) {
		return this.findWhereOrdered(queryParameters);
	}

	protected List<T> findWhereOrdered(PredicateAndOrderBuilder<T> predicateAndOrderBuilder) {
		return findWhereOrdered(new QueryParams<>(predicateAndOrderBuilder));
	}

	protected List<T> findWhereOrdered(
			PredicateAndOrderBuilder<T> predicateAndOrderBuilder,
			ResultGraph<T> resultGraph) {
		return this.findWhereOrdered(new QueryParams<>(
				predicateAndOrderBuilder,
				resultGraph));
	}

	protected List<T> findWhereOrdered(QueryParams<T> queryParameters) {
		return select(queryParameters).list();
	}

	protected List<T> findAll() {
		return this.findAll(null);
	}

	protected List<T> findAll(ResultGraph<T> resultGraph) {
		return this.find((cb, root, criteriaQuery, omitSorting) -> {}, resultGraph);
	}

	protected T loadWhere(QueryParams<T> queryParams) {
		return select(queryParams).single();
	}

	protected T loadWhere(PredicateBuilder<T> predicateBuilder, ResultGraph<T> resultGraph) {
		return this.loadWhere(new QueryParams<>(predicateBuilder, resultGraph, false));
	}

	protected T loadWhere(PredicateBuilder<T> predicateBuilder) {
		return loadWhere(new QueryParams<>(predicateBuilder));
	}

	protected T loadByPk(P pkValue) {
		return loadByPk(pkValue, null);
	}

	protected T loadByPk(P pkValue, ResultGraph<T> resultGraph) {
		return this.loadWhere((cb, root) -> cb.equal(root.get(this.pkField), pkValue), resultGraph);
	}

	protected Optional<T> getWhere(QueryParams<T> queryParams) {
		return select(queryParams).optional();
	}

	protected Optional<T> getWhere(PredicateBuilder<T> predicateBuilder, ResultGraph<T> resultGraph) {
		return this.getWhere(new QueryParams<>(predicateBuilder, resultGraph, false));
	}

	protected Optional<T> getWhere(PredicateBuilder<T> predicateBuilder) {
		return getWhere(new QueryParams<>(predicateBuilder));
	}

	protected Optional<T> getByPk(P pkValue) {
		return Optional.ofNullable(this.em().find(this.entityClass(), pkValue));
	}

	protected Optional<T> getByPk(P pkValue, ResultGraph<T> resultGraph) {
		return this.getWhere((cb, root) -> cb.equal(root.get(this.pkField), pkValue), resultGraph);
	}

	protected long countWhere(PredicateBuilder<T> predicateBuilder) {
		return countWhere(PredicateAndOrderBuilder.of(predicateBuilder).toQueryBuilder(false), false);
	}

	protected long countWhere(PredicateBuilder<T> predicateBuilder, boolean distinct) {
		return countWhere(PredicateAndOrderBuilder.of(predicateBuilder).toQueryBuilder(false), distinct);
	}

	protected long countWhere(
			QueryBuilder<T> queryBuilder,
			boolean distinct) {
		return select(new QueryParams<>(queryBuilder, null, distinct)).count();
	}

	protected ResultPage<T> pageWhere(
			PredicateAndOrderBuilder<T> predicateAndOrderBuilder,
			int pageNumber,
			int pageSize) {
		return pageWhere(new PagingParams<>(
				predicateAndOrderBuilder,
				pageNumber,
				pageSize));
	}

	protected ResultPage<T> pageWhere(
			PredicateAndOrderBuilder<T> predicateAndOrderBuilder,
			int pageNumber,
			int pageSize,
			ResultGraph<T> resultGraph) {
		return pageWhere(new PagingParams<>(
				predicateAndOrderBuilder,
				pageNumber,
				pageSize,
				resultGraph));
	}


	protected ResultPage<T> pageWhere(
			PredicateAndOrderBuilder<T> predicateAndOrderBuilder,
			int pageNumber,
			int pageSize,
			boolean distinct,
			ResultGraph<T> resultGraph) {
		return pageWhere(new PagingParams<>(
				predicateAndOrderBuilder,
				pageNumber,
				pageSize,
				resultGraph,
				distinct
		));
	}

	protected ResultPage<T> pageWhere(PagingParams<T> pagingParams) {
		return select(pagingParams.getQueryParams())
				.page(pagingParams.getPageNumber(), pagingParams.getPageSize());
	}

	protected void persist(T entity) {
		this.em().persist(entity);
	}

	protected T merge(T entity) {
		return this.em().merge(entity);
	}

	protected void remove(T entity) {
		this.em().remove(entity);
	}

	protected void removeByPk(P entityPk) {
		this.getByPk(entityPk).ifPresent(this::remove);
	}

	/**
	 * Deletes all matching entities directly in the database, using a single bulk delete query.
	 * <p>
	 * Entities already loaded in the persistence context stay there, so for example {@link #getByPk(Object)} may still
	 * return a deleted entity. If you keep using the same {@code EntityManager}, call {@code em().flush()} before this
	 * method, so that pending changes are not lost, and {@code em().clear()} after it. Clearing detaches all loaded
	 * entities.
	 * <p>
	 * JPA cascades, orphan removal and optimistic lock checks are not applied. If you need them, load the entities and
	 * call {@link #remove(Object)} for each of them.
	 *
	 * @return number of deleted entities
	 */
	protected int removeWhere(PredicateBuilder<T> predicateBuilder) {
		CriteriaBuilder cb = em().getCriteriaBuilder();
		CriteriaDelete<T> delete = cb.createCriteriaDelete(this.entityClass());
		Root<T> root = delete.from(this.entityClass());
		delete.where(predicateBuilder.build(cb, root));
		return em().createQuery(delete).executeUpdate();
	}

	protected Select<T> select() {
		return Select.from(this.entityClass(), this.em());
	}
}
