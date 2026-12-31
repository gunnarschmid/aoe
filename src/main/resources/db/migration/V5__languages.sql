-- UC-036: the account's language (BR-04; NULL = follow the browser) and system news as a
-- message with parameters, so that every reader sees it in their language (BR-07).
ALTER TABLE app_user ADD COLUMN language VARCHAR(10);
ALTER TABLE news_item ADD COLUMN message_key VARCHAR(100);
ALTER TABLE news_item ADD COLUMN message_args TEXT;
