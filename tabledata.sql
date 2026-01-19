CREATE TABLE chat_room (
                           room_id UUID PRIMARY KEY,
                           user_id VARCHAR(100) NOT NULL,
                           admin_id VARCHAR(100),
                           created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE TABLE chat_message (
                              message_id UUID PRIMARY KEY,
                              room_id UUID NOT NULL REFERENCES chat_room(room_id),
                              sender_id VARCHAR(100) NOT NULL,
                              receiver_id VARCHAR(100) NOT NULL,
                              message_text TEXT,
                              image_url TEXT,
                              message_type VARCHAR(50) NOT NULL, -- text, image, emoji
                              created_at TIMESTAMPTZ DEFAULT NOW()
);


