# Review checklist

- Trace the changed path from the public entry point. Check whether validation and authorization happen before side effects.
- Check how the code handles empty values, malformed input, partial failures, retries, and concurrent calls.
- Compare entity mappings with migrations. Review transaction boundaries, uniqueness, and compatibility with existing data when relevant.
- Check that logs and error responses avoid exposing secrets. Describe concrete impact without including sensitive values.
- For each finding, record the location, the triggering condition, and the resulting behavior. Prioritize reproducible problems.
- 
