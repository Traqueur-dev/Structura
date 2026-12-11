# Security policy

## Supported versions

Security fixes go into the latest release.

| Version | Supported |
|---------|-----------|
| 3.x     | yes       |
| < 3.0   | no        |

## Reporting a vulnerability

Please do not open a public issue. Use GitHub's private vulnerability reporting instead: **Security** tab of
the repository, then **Report a vulnerability**.

Structura reads files with SnakeYAML 2, which refuses global tags (such as `!!java.net.URL`) by default, and it
only instantiates the records and enums you ask it to read, the types implementing `Loadable`. A way around
either is a vulnerability: please report it.
