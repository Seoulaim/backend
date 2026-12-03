-- 장소 제보 (#80, A-5)
-- 회원이 멤버(1~5명)와 가게 이름·사연·위치(주소나 지도 링크 자유 텍스트)를 보내면 어드민이 검토한다
-- 회원 탈퇴 시에도 행은 남긴다 (inquiries 와 같음: users 행이 남고 이메일만 지워진다)
CREATE TABLE place_suggestions (
    id            uuid          PRIMARY KEY,
    user_id       uuid          NOT NULL REFERENCES users (id),
    name          varchar(60)   NOT NULL,
    story         varchar(300),
    location_text varchar(1000) NOT NULL,
    artist_ids    jsonb         NOT NULL, -- 멤버 id 배열, 요청 순서 (artists 는 FK 대신 접수 시 검증)
    language      varchar(5)    NOT NULL CHECK (language IN ('en', 'ko', 'zh', 'ja')),
    status        varchar(20)   NOT NULL DEFAULT 'RECEIVED'
        CHECK (status IN ('RECEIVED', 'REVIEWED', 'ACCEPTED', 'REJECTED')),
    admin_memo    text, -- 어드민 전용 메모. 회원에게 보내지 않는다
    created_at    timestamptz   NOT NULL,
    updated_at    timestamptz   NOT NULL
);

CREATE INDEX idx_place_suggestions_status_created_at ON place_suggestions (status, created_at);
-- 회원별 하루 제출 건수 확인용
CREATE INDEX idx_place_suggestions_user_id_created_at ON place_suggestions (user_id, created_at);
