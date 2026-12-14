import pytest

from .scenario import Scenario


@pytest.fixture
def s() -> Scenario:
    """Un banc d'essai neuf pour chaque test."""
    return Scenario()
