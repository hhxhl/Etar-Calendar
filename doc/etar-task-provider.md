# Etar task sync provider

The only task database is Etar's `tasks.db`. The single provider supports an ordinary client mode and the existing DMFS sync mode.

- Release package: `ws.xsoh.etar`.
- Authority: `ws.xsoh.etar.tasks` (derived from applicationId).
- Permissions: `ws.xsoh.etar.permission.READ_TASKS`, `ws.xsoh.etar.permission.WRITE_TASKS` (dangerous; request runtime user consent).
- Both modes use Android runtime read/write permissions. Sync mode scopes operations to the explicit non-local account_name and account_type; no authenticator identity, fixed package or signing-certificate check. An authorized app can select any non-local sync account, just as the URI-based model allows.
- Paths: `tasklists[/id]`, `tasks[/id]`, `properties[/id]`. All sync operations require the DMFS account_name, account_type and caller_is_syncadapter=true parameters, except the legacy DAVx5 account rename operation, which is accepted without account type only if the old name uniquely identifies one non-local account type; ambiguous names require an explicit sync account. Renaming into an existing account is rejected.
- CRUD and transactional applyBatch support; tasks?load_properties=1 supports the DMFS relation query.
- No local list is exposed to DAVx5. Etar marks synced local edits dirty and sends the sync notification. Synced local deletion creates a tombstone; the sync adapter physically deletes it after synchronization.
- Fields use the DMFS contract; tasklists.sync_version is the serialized sync state, tasklists.sync1 is collection URL, tasks.sync_version is SEQUENCE, tasks.sync1 is ETag, tasks.sync2 is sync flags.
- All-day DTSTART and DUE share is_allday. A synced DUE must be later than DTSTART.
- Alarm data resides in properties: mimetype vnd.android.cursor.item/alarm, data0 = minutes before, data1 = DUE (1) or DTSTART (2), data2 = message, data3 = action. Etar extension data4 = absolute UTC epoch milliseconds (nullable; when set, data0/data1 are null). DAVx5 needs to preserve absolute triggers through this field instead of converting to relative minutes.
- alarm_at/alarm_fired, recurrence_anchor, repeat_minute and show_countdown are local-only fields. Recalculate derived alarm state after committed provider mutations.
- Etar currently presents one alarm per task, four preset recurrence rules and no recurrence exceptions; remote additional data is preserved where the existing DMFS mapping supports it. Moving existing remote tasks across lists is disabled until the delete-and-create sync operation is implemented.
- No database migration from the previous development schema. Use a clean task database when testing.

DAVx5's existing Etar integration still enforces matching signatures in its own code and needs updating separately. Runtime permission upgrade and sync have not yet been tested.

## Ordinary client mode

Omit caller_is_syncadapter. Read or write permission is enforced by Android on the same authority. Use tasklists (read only), tasks, or tasks/{id}. Queries support an optional list_id URI parameter on tasks and explicit business-column projections; SQL selection and custom sort are not supported. No properties or sync metadata are accessible in this mode.

- List columns: _id, list_name, list_color, visible, account_name, account_type, writable.
- Task columns: _id, list_id, title, description, dtstart, due, is_allday, tz, status, priority, rrule, url, alarm_at, writable.
- Insert tasks with explicit list_id and title. Update/delete one task via its item URI. Updates change only supplied fields; status 0 or 2 toggles completion via TaskStore; status 1 is read-only. alarm_at sets an absolute UTC millisecond reminder; explicit null disables it. Null dtstart/due clears that time.
- dtstart/due are epoch milliseconds, or UTC midnight for all-day dates. A synced task with both times requires due > dtstart. Do not move tasks or change recurring dates through this API; recurrence creation/editing and list management remain in Etar. Completing a recurring task uses existing TaskStore recurrence logic.
- Client writes go through TaskStore so dirty flags, deletion tombstones, alarms, widgets and sync notifications follow the same logic as the UI. Client batches are not supported; sync batches remain atomic.

## Explicit default targets (read only)

Etar stores the user's explicitly selected calendar and task-list defaults locally, independently of sync data. Query `content://ws.xsoh.etar.defaults/calendar` with Android READ_CALENDAR, or `content://ws.xsoh.etar.defaults/tasklist` with Etar READ_TASKS. Both accept the projection `["_id"]` (or null), no SQL selection/sort, and return zero rows if no valid default is set. Writes are not supported. A missing or no-longer-eligible default is cleared on read. For ordinary task insertion, clients must still supply an explicit valid list_id after resolving the destination; the sync interface is unchanged.
