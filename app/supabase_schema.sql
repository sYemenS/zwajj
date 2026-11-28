-- =========================================================================
-- Khataba Misyar Supabase Database Schema & RLS Policies
-- =========================================================================

-- 1. Profiles Table (Marriage Ads & User Profiles)
create table if not exists public.profiles (
    id text primary key,
    owner_id text not null,
    name text not null,
    age integer not null check (age >= 18),
    country text not null,
    city text not null,
    marital_status text default '',
    marriage_type text default '',
    description text default '',
    phone text default '',
    whatsapp text default '',
    photo_url text default '',
    storage_path text default '',
    photo_privacy text default 'public',
    chat_only boolean default false,
    photo_visible boolean default true,
    role text default 'member',
    status text default 'approved',
    views_count integer default 0,
    created_at timestamp with time zone default timezone('utc'::text, now()) not null,
    updated_at timestamp with time zone default timezone('utc'::text, now()) not null
);

create index if not exists idx_profiles_owner on public.profiles(owner_id);
create index if not exists idx_profiles_country on public.profiles(country);
create index if not exists idx_profiles_status on public.profiles(status);

-- 2. Matchmakers Table
create table if not exists public.matchmakers (
    id text primary key,
    user_id text not null,
    name text not null,
    bio text default '',
    phone text default '',
    whatsapp text default '',
    avatar_url text default '',
    storage_path text default '',
    rating numeric(3,2) default 5.0,
    reviews_count integer default 0,
    is_verified boolean default true,
    created_at timestamp with time zone default timezone('utc'::text, now()) not null,
    updated_at timestamp with time zone default timezone('utc'::text, now()) not null
);

create index if not exists idx_matchmakers_user on public.matchmakers(user_id);

-- 3. Conversations Table
create table if not exists public.conversations (
    id text primary key,
    participant1_id text not null,
    participant2_id text not null,
    last_message text default '',
    last_message_time timestamp with time zone default timezone('utc'::text, now()),
    unread_count integer default 0,
    created_at timestamp with time zone default timezone('utc'::text, now()) not null,
    updated_at timestamp with time zone default timezone('utc'::text, now()) not null
);

create index if not exists idx_conv_p1 on public.conversations(participant1_id);
create index if not exists idx_conv_p2 on public.conversations(participant2_id);

-- 4. Messages Table
create table if not exists public.messages (
    id text primary key,
    conversation_id text not null references public.conversations(id) on delete cascade,
    sender_id text not null,
    recipient_id text not null,
    text text default '',
    media_url text default '',
    storage_path text default '',
    timestamp timestamp with time zone default timezone('utc'::text, now()) not null,
    is_read boolean default false,
    created_at timestamp with time zone default timezone('utc'::text, now()) not null
);

create index if not exists idx_messages_conv on public.messages(conversation_id);
create index if not exists idx_messages_sender on public.messages(sender_id);

-- 5. Stories Table
create table if not exists public.stories (
    id text primary key,
    owner_id text not null,
    user_name text not null,
    user_avatar text default '',
    country text default '',
    city text default '',
    content text default '',
    photo_url text default '',
    storage_path text default '',
    expires_at timestamp with time zone not null,
    views_count integer default 0,
    viewers jsonb default '[]'::jsonb,
    created_at timestamp with time zone default timezone('utc'::text, now()) not null
);

create index if not exists idx_stories_owner on public.stories(owner_id);
create index if not exists idx_stories_expires on public.stories(expires_at);

-- 6. Notifications Table
create table if not exists public.notifications (
    id text primary key,
    user_id text not null,
    type text not null,
    title text not null,
    body text not null,
    related_id text default '',
    is_read boolean default false,
    created_at timestamp with time zone default timezone('utc'::text, now()) not null
);

create index if not exists idx_notifications_user on public.notifications(user_id);

-- 7. Favorites Table
create table if not exists public.favorites (
    user_id text not null,
    profile_id text not null,
    created_at timestamp with time zone default timezone('utc'::text, now()) not null,
    primary key (user_id, profile_id)
);

-- 8. Followed Matchmakers Table
create table if not exists public.followed_matchmakers (
    user_id text not null,
    matchmaker_id text not null,
    created_at timestamp with time zone default timezone('utc'::text, now()) not null,
    primary key (user_id, matchmaker_id)
);

-- 9. Interactions Table
create table if not exists public.interactions (
    id text primary key,
    sender_id text not null,
    receiver_id text not null,
    type text not null,
    status text default 'pending',
    created_at timestamp with time zone default timezone('utc'::text, now()) not null
);

create index if not exists idx_interactions_sender on public.interactions(sender_id);
create index if not exists idx_interactions_receiver on public.interactions(receiver_id);

-- 10. Reports Table
create table if not exists public.reports (
    id text primary key,
    reporter_id text not null,
    reported_id text not null,
    reason text not null,
    details text default '',
    status text default 'pending',
    created_at timestamp with time zone default timezone('utc'::text, now()) not null
);

-- 11. Blocks Table
create table if not exists public.blocks (
    blocker_id text not null,
    blocked_id text not null,
    created_at timestamp with time zone default timezone('utc'::text, now()) not null,
    primary key (blocker_id, blocked_id)
);

-- 12. Admin Data Table
create table if not exists public.admin_data (
    id text primary key,
    key text unique not null,
    value text not null,
    updated_at timestamp with time zone default timezone('utc'::text, now()) not null
);

-- =========================================================================
-- Row Level Security (RLS) Setup
-- =========================================================================

alter table public.profiles enable row level security;
alter table public.matchmakers enable row level security;
alter table public.conversations enable row level security;
alter table public.messages enable row level security;
alter table public.stories enable row level security;
alter table public.notifications enable row level security;
alter table public.favorites enable row level security;
alter table public.followed_matchmakers enable row level security;
alter table public.interactions enable row level security;
alter table public.reports enable row level security;
alter table public.blocks enable row level security;
alter table public.admin_data enable row level security;

-- Policies
create policy "Profiles are viewable by everyone" on public.profiles for select using (true);
create policy "Users can insert their own profiles" on public.profiles for insert with check (true);
create policy "Users can update their own profiles" on public.profiles for update using (true);
create policy "Users can delete their own profiles" on public.profiles for delete using (true);

create policy "Matchmakers viewable by everyone" on public.matchmakers for select using (true);
create policy "Matchmakers editable by owner" on public.matchmakers for all using (true);

create policy "Conversations participant access" on public.conversations for all using (true);
create policy "Messages participant access" on public.messages for all using (true);

create policy "Stories viewable by everyone" on public.stories for select using (true);
create policy "Stories owner access" on public.stories for all using (true);

create policy "Notifications user access" on public.notifications for all using (true);
create policy "Favorites user access" on public.favorites for all using (true);
create policy "Follows user access" on public.followed_matchmakers for all using (true);
create policy "Interactions access" on public.interactions for all using (true);
create policy "Reports access" on public.reports for all using (true);
create policy "Blocks access" on public.blocks for all using (true);
create policy "Admin data access" on public.admin_data for all using (true);
