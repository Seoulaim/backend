-- 장소 ↔ 아티스트 연결의 소개 문구 언어별 컬럼 (#80)
-- 기존 description 은 그대로 둔다 (공개 응답에서 언어별 값이 없을 때 대체값으로 사용). 데이터 이동 없음
ALTER TABLE artist_places
    ADD COLUMN description_en varchar(500),
    ADD COLUMN description_ko varchar(500),
    ADD COLUMN description_ja varchar(500),
    ADD COLUMN description_zh varchar(500);
