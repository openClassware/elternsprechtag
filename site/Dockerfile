# Packs the built docs site as the image `ghcr.io/openclassware/elternsprechtag-docs`.
#
# The image is only a transport container: no web server, no shell, only the static files under
# `/site`. How to get them out is described in `docs/deploy.md` under "Doku-Image".
#
# The build context is the finished `site/dist`, not `site/` — that way neither `node_modules` nor a
# source ends up in the context:
#
#   docker build -f site/Dockerfile site/dist
FROM scratch

# The source links the GHCR package to the repository.
LABEL org.opencontainers.image.source="https://github.com/openClassware/elternsprechtag" \
      org.opencontainers.image.description="Static files of the user documentation under /site" \
      org.opencontainers.image.licenses="Apache-2.0"

COPY . /site/

# `docker create` refuses an image without a command. It is never executed — there is nothing
# executable in the image —, it only makes `docker create` without a further argument possible.
CMD ["/site/index.html"]
