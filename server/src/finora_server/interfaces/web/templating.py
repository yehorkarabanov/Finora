"""Pages for people, made with Jinja. Templates say their texts with `_("…")`, and Babel finds them there."""

from functools import partial

from jinja2 import Environment, PackageLoader, StrictUndefined
from starlette.templating import Jinja2Templates

from finora_server.infrastructure import i18n
from finora_server.interfaces.web.files import asset


def open_templates(package: str) -> Jinja2Templates:
    """Those in the folder `templates` of [package]."""
    environment = Environment(
        loader=PackageLoader(package),
        extensions=["jinja2.ext.i18n"],
        autoescape=True,
        undefined=StrictUndefined,
        trim_blocks=True,
        lstrip_blocks=True,
    )
    environment.install_gettext_callables(i18n.gettext, i18n.ngettext, newstyle=True)  # ty: ignore[missing-attribute] - added by the extension
    environment.filters |= {
        "asset": partial(asset, package),
        "ago": i18n.ago,
        "date": i18n.short_date,
        "date_and_time": i18n.date_and_time,
        "size": i18n.size,
    }
    return Jinja2Templates(env=environment, context_processors=[lambda _: {"language": i18n.current_language()}])
