from fastapi import APIRouter, Depends, HTTPException, Response, status
from sqlalchemy import func, or_, select
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from ..db import get_db
from ..models import Company, Contact
from ..schemas import ContactIn, ContactOut, ContactPatch, Page

router = APIRouter(prefix="/contacts", tags=["contacts"])


def _check_company(db: Session, company_id: int | None):
    if company_id is not None and db.get(Company, company_id) is None:
        raise HTTPException(422, "company_id does not exist")


def _commit_or_409(db: Session):
    try:
        db.commit()
    except IntegrityError:
        db.rollback()
        raise HTTPException(status.HTTP_409_CONFLICT, "email already exists")


@router.post("", response_model=ContactOut, status_code=status.HTTP_201_CREATED)
def create_contact(body: ContactIn, response: Response, db: Session = Depends(get_db)):
    _check_company(db, body.company_id)
    contact = Contact(**body.model_dump())
    db.add(contact)
    _commit_or_409(db)
    db.refresh(contact)
    response.headers["Location"] = f"/contacts/{contact.id}"
    return contact


@router.get("", response_model=Page[ContactOut])
def list_contacts(
    company_id: int | None = None,
    q: str | None = None,
    limit: int = 20,
    offset: int = 0,
    db: Session = Depends(get_db),
):
    limit = max(1, min(limit, 100))
    stmt = select(Contact)
    if company_id is not None:
        stmt = stmt.where(Contact.company_id == company_id)
    if q:
        like = f"%{q}%"
        stmt = stmt.where(or_(Contact.last_name.ilike(like), Contact.email.ilike(like)))
    total = db.scalar(select(func.count()).select_from(stmt.subquery()))
    rows = db.scalars(stmt.order_by(Contact.id).limit(limit).offset(offset)).all()
    return Page(items=rows, total=total, limit=limit, offset=offset)


@router.get("/{contact_id}", response_model=ContactOut)
def get_contact(contact_id: int, db: Session = Depends(get_db)):
    contact = db.get(Contact, contact_id)
    if not contact:
        raise HTTPException(status.HTTP_404_NOT_FOUND, "contact not found")
    return contact


@router.patch("/{contact_id}", response_model=ContactOut)
def update_contact(contact_id: int, body: ContactPatch, db: Session = Depends(get_db)):
    contact = db.get(Contact, contact_id)
    if not contact:
        raise HTTPException(status.HTTP_404_NOT_FOUND, "contact not found")
    changes = body.model_dump(exclude_unset=True)
    if "company_id" in changes:
        _check_company(db, changes["company_id"])
    for key, value in changes.items():
        setattr(contact, key, value)
    _commit_or_409(db)
    db.refresh(contact)
    return contact


@router.delete("/{contact_id}", status_code=status.HTTP_204_NO_CONTENT)
def delete_contact(contact_id: int, db: Session = Depends(get_db)):
    contact = db.get(Contact, contact_id)
    if not contact:
        raise HTTPException(status.HTTP_404_NOT_FOUND, "contact not found")
    db.delete(contact)
    db.commit()
