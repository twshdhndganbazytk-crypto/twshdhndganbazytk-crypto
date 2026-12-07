export interface DbError {
  message: string;
  code?: string | null;
  details?: string | null;
  hint?: string | null;
}

export interface DbResult<T = unknown> {
  data: T;
  error: DbError | null;
}

export type DbRow = Record<string, unknown>;

export interface DbFilterBuilder<T = DbRow[] | null> extends PromiseLike<DbResult<T>> {
  eq(column: string, value: unknown): DbFilterBuilder<T>;
  is(column: string, value: null | boolean): DbFilterBuilder<T>;
  gte(column: string, value: string | number): DbFilterBuilder<T>;
  order(column: string, options?: { ascending?: boolean }): DbFilterBuilder<T>;
  limit(count: number): DbFilterBuilder<T>;
  select(columns?: string): DbFilterBuilder<DbRow[] | null>;
  single(): PromiseLike<DbResult<DbRow | null>>;
  maybeSingle(): PromiseLike<DbResult<DbRow | null>>;
}

export interface DbTableClient {
  select(columns?: string): DbFilterBuilder<DbRow[] | null>;
  insert(values: DbRow | DbRow[]): DbFilterBuilder<DbRow[] | null>;
  update(values: DbRow): DbFilterBuilder<DbRow[] | null>;
  upsert(
    values: DbRow | DbRow[],
    options?: { onConflict?: string }
  ): DbFilterBuilder<DbRow[] | null>;
}

export interface AuthUserSummary {
  id: string;
  email?: string | null;
}

export interface SupportDbClient {
  from(table: string): DbTableClient;
  rpc(fn: string, args?: Record<string, unknown>): PromiseLike<DbResult<unknown>>;
  auth: {
    getUser(jwt?: string): Promise<{
      data: { user: AuthUserSummary | null };
      error: DbError | null;
    }>;
  };
}
