import { useEffect, useState } from 'react'
import api from '../api'

export default function Avatar({ name, photoUrl, size = 'md' }) {
  const [image, setImage] = useState('')
  const initials = name?.split(' ').filter(Boolean).map((part) => part[0]).slice(0, 2).join('').toUpperCase() || 'EH'
  useEffect(() => {
    if (!photoUrl) { setImage(''); return }
    let active = true
    let objectUrl = ''
    api.get(photoUrl, { responseType: 'blob' }).then(({ data }) => {
      objectUrl = URL.createObjectURL(data)
      if (active) setImage(objectUrl)
      else URL.revokeObjectURL(objectUrl)
    }).catch(() => { if (active) setImage('') })
    return () => { active = false; if (objectUrl) URL.revokeObjectURL(objectUrl) }
  }, [photoUrl])
  return <div className={`avatar avatar-${size}`}>{image ? <img src={image} alt="" /> : initials}</div>
}
