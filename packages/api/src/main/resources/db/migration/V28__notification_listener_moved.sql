-- NotificationListener moved to notification.internal (AD-047). The event publication registry finds the listener of a
-- publication by this text, the class and method signature, so what is still pending must name the new class or it is
-- never delivered. Every row of the table is pending or failed (completion mode delete, AD-035), and there is no
-- archive table.
UPDATE event_publication
SET listener_id = replace(
  listener_id,
  'br.edu.ctforum.notification.NotificationListener.',
  'br.edu.ctforum.notification.internal.NotificationListener.'
)
WHERE listener_id LIKE 'br.edu.ctforum.notification.NotificationListener.%';
