-- The record of calls from other apps: when, which app and what came of it. No names, titles or keys.
CREATE TABLE app_call (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  called_at timestamptz NOT NULL,
  -- The calling app's name, or 'unknown'.
  app text NOT NULL,
  result text NOT NULL CHECK (result IN ('answered', 'refused', 'failed'))
);
CREATE INDEX app_call_called_at ON app_call (called_at);

GRANT SELECT, INSERT ON app_call TO ${appUser};

-- The app's login can't delete. This runs with the owner's rights and can only remove old entries.
CREATE FUNCTION delete_old_app_calls() RETURNS void
  LANGUAGE sql SECURITY DEFINER SET search_path = pg_catalog, pg_temp
  AS $$ DELETE FROM public.app_call WHERE called_at < now() - interval '1 year' $$;

REVOKE ALL ON FUNCTION delete_old_app_calls() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION delete_old_app_calls() TO ${appUser};
