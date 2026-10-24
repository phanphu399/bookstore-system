ALTER TABLE banners
ADD COLUMN video_url varchar(1000),
ADD COLUMN is_video_muted boolean NOT NULL DEFAULT true;
