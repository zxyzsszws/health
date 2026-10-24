-- Only needed if the initial media table was installed before source_name was added.
ALTER TABLE haiwu_shop.MEDIA_FILE ADD COLUMN source_name VARCHAR(128) NULL;
ALTER TABLE haiwu_user.MEDIA_FILE ADD COLUMN source_name VARCHAR(128) NULL;
