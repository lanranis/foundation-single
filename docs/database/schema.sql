-- Foundation 数据库初始化脚本
--
-- 用途：在空数据库中创建项目所需的全部数据库对象，并写入必要的初始化数据。
-- 维护：建表、约束、索引、注释和 RLS 集中放在“数据库结构”区域；
--       初始化数据集中放在“初始化数据”区域。同类内容通过注释分区，不按表拆文件。
-- 执行：脚本按从上到下的顺序执行。修改远端数据库前，必须先同步更新本文件。
-- 规则：连接、命名、结构和权限约定见同目录 README.md。

begin;

-- ============================================================================
-- 1. 数据库结构
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1.1 public.tcomm_dict：平台公共字典
--
-- dict_type 表示字典类型，例如 order_status；
-- dict_code 表示类型内唯一编码，例如 paid；
-- dict_name 表示展示名称，例如 已支付。
-- ----------------------------------------------------------------------------
create table public.tcomm_dict (
    id bigint generated always as identity,
    dict_type varchar(64) not null,
    dict_code varchar(64) not null,
    dict_name varchar(128) not null,
    sort_order integer not null default 0,
    enabled boolean not null default true,
    remark varchar(500),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),

    constraint pk_tcomm_dict primary key (id),
    constraint uk_tcomm_dict_type_code unique (dict_type, dict_code),
    constraint ck_tcomm_dict_type_not_blank check (btrim(dict_type) <> ''),
    constraint ck_tcomm_dict_code_not_blank check (btrim(dict_code) <> ''),
    constraint ck_tcomm_dict_name_not_blank check (btrim(dict_name) <> ''),
    constraint ck_tcomm_dict_sort_order check (sort_order >= 0)
);

create index idx_tcomm_dict_lookup
    on public.tcomm_dict (dict_type, enabled, sort_order, id);

comment on table public.tcomm_dict is '平台公共字典';
comment on column public.tcomm_dict.id is '主键';
comment on column public.tcomm_dict.dict_type is '字典类型编码';
comment on column public.tcomm_dict.dict_code is '字典项编码，在同一类型内唯一';
comment on column public.tcomm_dict.dict_name is '字典项显示名称';
comment on column public.tcomm_dict.sort_order is '同一类型内的显示顺序';
comment on column public.tcomm_dict.enabled is '是否启用';
comment on column public.tcomm_dict.remark is '备注';
comment on column public.tcomm_dict.created_at is '创建时间';
comment on column public.tcomm_dict.updated_at is '更新时间，由写入方维护';

alter table public.tcomm_dict enable row level security;

-- 1.2 用户及登录身份：usr 为用户与认证领域
create table public.tusr_user (
    id bigint generated always as identity primary key,
    login_name varchar(64),
    normalized_login_name varchar(64) unique,
    nickname varchar(64),
    avatar_url text,
    status_type varchar(64) not null default 'user_status' check (status_type = 'user_status'),
    status varchar(64) not null default 'active',
    wechat_platform_key varchar(64),
    wechat_unionid varchar(64),
    last_login_at timestamptz,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    version integer not null default 0 check (version >= 0),
    constraint ck_tusr_user_login_name check (
        (login_name is null and normalized_login_name is null)
        or (login_name is not null and normalized_login_name is not null
            and login_name ~ '^[A-Za-z0-9_]{3,64}$'
            and normalized_login_name = lower(login_name))
    ),
    constraint fk_tusr_user_status foreign key (status_type, status)
        references public.tcomm_dict (dict_type, dict_code),
    constraint ck_tusr_user_wechat check (
        (wechat_unionid is null or (btrim(wechat_unionid) <> '' and wechat_platform_key is not null))
        and (wechat_platform_key is null or btrim(wechat_platform_key) <> '')
    )
);
create unique index uk_tusr_user_wechat_union on public.tusr_user
    (wechat_platform_key, wechat_unionid) where wechat_unionid is not null;
-- 支持字典外键的引用检查与状态筛选。
create index idx_tusr_user_status on public.tusr_user(status_type, status);

create table public.tusr_password_identity (
    id bigint generated always as identity primary key,
    user_id bigint not null unique references public.tusr_user(id),
    password_hash varchar(255) not null check (btrim(password_hash) <> ''),
    password_changed_at timestamptz not null default now(),
    failed_attempts integer not null default 0 check (failed_attempts >= 0),
    locked_until timestamptz,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table public.tusr_wechat_identity (
    id bigint generated always as identity primary key,
    user_id bigint not null references public.tusr_user(id),
    channel_type varchar(64) not null default 'wechat_channel' check (channel_type = 'wechat_channel'),
    channel varchar(64) not null,
    app_id varchar(64) not null check (btrim(app_id) <> ''),
    openid varchar(64) not null check (btrim(openid) <> ''),
    last_login_at timestamptz,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    constraint fk_tusr_wechat_channel foreign key (channel_type, channel)
        references public.tcomm_dict(dict_type, dict_code),
    constraint uk_tusr_wechat_openid unique(app_id, openid),
    constraint uk_tusr_wechat_user_app unique(user_id, app_id)
);

alter table public.tusr_user enable row level security;
-- 支持字典外键的引用检查与渠道筛选。
create index idx_tusr_wechat_channel on public.tusr_wechat_identity(channel_type, channel);
alter table public.tusr_password_identity enable row level security;
alter table public.tusr_wechat_identity enable row level security;
revoke all on public.tusr_user, public.tusr_password_identity, public.tusr_wechat_identity
    from anon, authenticated;

comment on table public.tusr_user is '系统用户主体，一名用户最多绑定一个微信账号';
comment on table public.tusr_password_identity is '账号密码身份，一名用户最多一条';
comment on table public.tusr_wechat_identity is '微信应用身份，小程序和网站通过各自 AppID/OpenID 关联用户';
comment on column public.tusr_user.id is '内部自增主键，无业务含义，不对外暴露';
comment on column public.tusr_user.login_name is '可修改的登录名，微信首次登录允许为空';
comment on column public.tusr_user.normalized_login_name is '转小写后的登录名，全局唯一，未设置时为空';
comment on column public.tusr_user.nickname is '昵称';
comment on column public.tusr_user.avatar_url is '头像地址';
comment on column public.tusr_user.status_type is '固定字典类型 user_status';
comment on column public.tusr_user.status is '用户状态，引用 user_status 字典';
comment on column public.tusr_user.wechat_platform_key is '配置中的微信开放平台账号标识';
comment on column public.tusr_user.wechat_unionid is '同一开放平台下的微信用户统一标识，允许为空';
comment on column public.tusr_user.last_login_at is '最近成功登录时间';
comment on column public.tusr_user.created_at is '创建时间';
comment on column public.tusr_user.updated_at is '更新时间，由应用维护';
comment on column public.tusr_user.version is '乐观锁版本号';
comment on column public.tusr_password_identity.id is '身份主键';
comment on column public.tusr_password_identity.user_id is '用户主键';
comment on column public.tusr_password_identity.password_hash is '带算法前缀的密码哈希，不存明文';
comment on column public.tusr_password_identity.password_changed_at is '密码设置或修改时间';
comment on column public.tusr_password_identity.failed_attempts is '连续密码错误次数';
comment on column public.tusr_password_identity.locked_until is '临时锁定截止时间';
comment on column public.tusr_password_identity.created_at is '创建时间';
comment on column public.tusr_password_identity.updated_at is '更新时间，由应用维护';
comment on column public.tusr_wechat_identity.id is '身份主键';
comment on column public.tusr_wechat_identity.user_id is '用户主键';
comment on column public.tusr_wechat_identity.channel_type is '固定字典类型 wechat_channel';
comment on column public.tusr_wechat_identity.channel is '登录渠道，引用 wechat_channel 字典';
comment on column public.tusr_wechat_identity.app_id is '微信应用 AppID';
comment on column public.tusr_wechat_identity.openid is '该 AppID 下的微信用户标识';
comment on column public.tusr_wechat_identity.last_login_at is '该身份最近成功登录时间';
comment on column public.tusr_wechat_identity.created_at is '创建时间';
comment on column public.tusr_wechat_identity.updated_at is '更新时间，由应用维护';


-- ============================================================================
-- 2. 初始化数据
--
-- 只写入应用正常运行必需且已确认的数据。字典数据使用
-- insert ... on conflict (dict_type, dict_code) do update，保证重复执行可控。
-- 初版预置用户状态与微信登录渠道；重复执行保留管理员设置的启用状态。
-- ============================================================================

insert into public.tcomm_dict(dict_type,dict_code,dict_name,sort_order,remark)
values
('user_status','active','正常',10,'允许登录'),
('user_status','disabled','停用',20,'禁止登录'),
('user_status','cancelled','注销',30,'禁止登录，保留身份唯一约束'),
('wechat_channel','mini_program','微信小程序',10,'小程序 code2Session'),
('wechat_channel','website','微信网站扫码',20,'微信开放平台网站 OAuth')
on conflict (dict_type,dict_code) do update set
    dict_name=excluded.dict_name,sort_order=excluded.sort_order,
    remark=excluded.remark,updated_at=now();
-- 重复初始化不覆盖管理员设置的 enabled。

commit;

-- ============================================================================
-- 3. 已有数据库迁移记录（不随空库初始化执行）
-- 2026-09-30 migrate_user_ids_and_login_names
-- 适用：用户三表主键仍为 UUID 的旧库；必须暂停应用写入后单独执行。
-- 保留 legacy_id/legacy_user_id 作为 UUID -> bigint 的恢复映射，不保留重复登录名。
-- 事务失败会回滚全部变更；提交后回退需依据旧 UUID 映射恢复外键与旧版代码，
-- 新增用户无旧 UUID，需要生成映射。禁止直接删除 legacy 列；核验并备份后再评估清理。
-- 登录名、哈希、用户资料及身份关联全部保留；重启应用清空旧 UUID 内存会话。
/* MIGRATION_BEGIN
begin;
set local lock_timeout = '10s';
lock table public.tusr_user, public.tusr_password_identity, public.tusr_wechat_identity
    in access exclusive mode;

alter table public.tusr_user
    add column login_name varchar(64),
    add column normalized_login_name varchar(64);
update public.tusr_user u set login_name=p.login_name, normalized_login_name=p.normalized_login_name
    from public.tusr_password_identity p where p.user_id=u.id;
alter table public.tusr_user
    add constraint uk_tusr_user_login_name unique(normalized_login_name),
    add constraint ck_tusr_user_login_name check (
        (login_name is null and normalized_login_name is null)
        or (login_name is not null and normalized_login_name is not null
            and login_name ~ '^[A-Za-z0-9_]{3,64}$'
            and normalized_login_name = lower(login_name))
    );

alter table public.tusr_password_identity drop constraint tusr_password_identity_user_id_fkey;
alter table public.tusr_wechat_identity drop constraint tusr_wechat_identity_user_id_fkey;
alter table public.tusr_user drop constraint tusr_user_pkey;
alter table public.tusr_user rename column id to legacy_id;
alter table public.tusr_user alter column legacy_id drop default,
    alter column legacy_id drop not null,
    add constraint uk_tusr_user_legacy_id unique(legacy_id),
    add column id bigint generated always as identity primary key;

alter table public.tusr_password_identity drop constraint tusr_password_identity_pkey,
    drop constraint tusr_password_identity_user_id_key;
alter table public.tusr_password_identity rename column id to legacy_id;
alter table public.tusr_password_identity rename column user_id to legacy_user_id;
alter table public.tusr_password_identity alter column legacy_id drop default,
    alter column legacy_id drop not null, alter column legacy_user_id drop not null,
    add constraint uk_tusr_password_legacy_id unique(legacy_id),
    add column id bigint generated always as identity primary key,
    add column user_id bigint;
update public.tusr_password_identity p set user_id=u.id
    from public.tusr_user u where p.legacy_user_id=u.legacy_id;
alter table public.tusr_password_identity alter column user_id set not null,
    add constraint tusr_password_identity_user_id_key unique(user_id),
    add constraint tusr_password_identity_user_id_fkey foreign key(user_id) references public.tusr_user(id),
    drop column login_name, drop column normalized_login_name;

alter table public.tusr_wechat_identity drop constraint tusr_wechat_identity_pkey,
    drop constraint uk_tusr_wechat_user_app;
alter table public.tusr_wechat_identity rename column id to legacy_id;
alter table public.tusr_wechat_identity rename column user_id to legacy_user_id;
alter table public.tusr_wechat_identity alter column legacy_id drop default,
    alter column legacy_id drop not null, alter column legacy_user_id drop not null,
    add constraint uk_tusr_wechat_legacy_id unique(legacy_id),
    add column id bigint generated always as identity primary key,
    add column user_id bigint;
update public.tusr_wechat_identity w set user_id=u.id
    from public.tusr_user u where w.legacy_user_id=u.legacy_id;
alter table public.tusr_wechat_identity alter column user_id set not null,
    add constraint tusr_wechat_identity_user_id_fkey foreign key(user_id) references public.tusr_user(id),
    add constraint uk_tusr_wechat_user_app unique(user_id, app_id);

alter table public.tcomm_dict alter column id set generated always;
comment on column public.tcomm_dict.id is '内部自增主键，无业务含义';
comment on column public.tusr_user.id is '内部自增主键，无业务含义，不对外暴露';
comment on column public.tusr_user.login_name is '可修改的登录名，微信首次登录允许为空';
comment on column public.tusr_user.normalized_login_name is '转小写后的登录名，全局唯一，未设置时为空';
comment on column public.tusr_password_identity.id is '内部自增身份主键';
comment on column public.tusr_password_identity.user_id is '内部用户自增主键';
comment on column public.tusr_wechat_identity.id is '内部自增身份主键';
comment on column public.tusr_wechat_identity.user_id is '内部用户自增主键';
comment on column public.tusr_user.legacy_id is '迁移前用户 UUID，仅用于恢复映射，不用于业务';
comment on column public.tusr_password_identity.legacy_id is '迁移前密码身份 UUID，仅用于恢复映射';
comment on column public.tusr_password_identity.legacy_user_id is '迁移前用户 UUID，仅用于恢复映射';
comment on column public.tusr_wechat_identity.legacy_id is '迁移前微信身份 UUID，仅用于恢复映射';
comment on column public.tusr_wechat_identity.legacy_user_id is '迁移前用户 UUID，仅用于恢复映射';
commit;
MIGRATION_END */
