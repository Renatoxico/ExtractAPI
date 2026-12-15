-- When the user confirmed a row the parser flagged for review ("Está certo").
-- Kept on the server so the web and the iOS app agree on what is still pending.
ALTER TABLE public.expense ADD COLUMN review_ack_at timestamptz;
