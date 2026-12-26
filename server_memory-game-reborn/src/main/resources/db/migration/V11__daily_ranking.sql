create table pk_daily_score (
    game_day date not null,
    player_id bigint not null references pk_user(id),
    memory_score integer not null check (memory_score between 0 and 100),
    schulte_score integer not null check (schulte_score between 0 and 100),
    colors_score integer not null check (colors_score between 0 and 100),
    total_score integer not null check (total_score = memory_score + schulte_score + colors_score),
    primary key (game_day, player_id)
);
create index ix_daily_total on pk_daily_score(game_day, total_score desc, player_id);
create index ix_daily_memory on pk_daily_score(game_day, memory_score desc, player_id);
create index ix_daily_schulte on pk_daily_score(game_day, schulte_score desc, player_id);
create index ix_daily_colors on pk_daily_score(game_day, colors_score desc, player_id);
